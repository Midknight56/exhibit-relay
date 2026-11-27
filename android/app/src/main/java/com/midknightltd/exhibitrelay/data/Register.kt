package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.logic.*
import kotlinx.serialization.json.*

private const val NUMBERING_KEY = "settings/numbering"
private const val APPROVED = "approved"
private const val REVIEWED = "reviewed"
private const val DRAFT = "draft"

internal val blankFields = CardFields(blankCardField, blankCardField, blankCardField, blankCardField, blankCardField)

private inline fun <reified T> Workspace.rows(kind: String): List<T> =
    domainRecords.asSequence()
        .filter { it.key.startsWith("$kind/") }
        .map { StoreJson.decodeFromJsonElement<T>(it.value) }
        .toList()

private val recordOrder = compareBy<VersionedRecord>({ it.created_at }, { it.id })

internal fun Workspace.registerRecords(): WorkspaceRecords = WorkspaceRecords(
    rows<SettingsRecord>("settings").sortedWith(recordOrder),
    rows<CardRecord>("cards").sortedWith(recordOrder),
    rows<ObjectRecord>("objects").sortedWith(recordOrder),
    rows<PlaceRecord>("places").sortedWith(recordOrder),
    rows<HistoryRecord>("history").sortedWith(compareBy({ it.at }, { it.id })),
)

internal fun Core.registerRecords(): WorkspaceRecords = workspace.value.registerRecords()

internal fun Core.registerTiles(snapshot: Workspace = workspace.value): WorkspaceTiles {
    val records = snapshot.registerRecords()
    return workspaceTiles(records.cards, records.objects, records.places, records.history)
}

internal fun Core.registerDuplicates(records: WorkspaceRecords = registerRecords()): List<DuplicateGroup> =
    unresolvedDuplicateGroups(records.objects, records.history)

internal fun Core.registerUnknowns(): Map<String, List<UnknownKind>> {
    val records = registerRecords()
    val proof = checkObjectProof(records.cards, records.places)
    return records.objects.associate { it.id to proof(it) }.filterValues { it.isNotEmpty() }
}

internal fun Core.createRegister(name: String, pattern: String): Boolean {
    val cleanName = name.trim()
    val cleanPattern = pattern.trim()
    if (cleanName.exhibitLength() !in 1..60 || cleanPattern.isEmpty()) return false
    val at = now()
    val record = WorkspaceRecord(newId(), name = cleanName, createdAt = at, updatedAt = at)
    val settings = SettingsRecord("numbering", cleanPattern, at, at, 1)
    return save({ current ->
        if (current.record != null) null
        else current.copy(record = record, tourDone = true, domainRecords = current.domainRecords +
            (NUMBERING_KEY to StoreJson.encodeToJsonElement(settings).jsonObject))
    }, "workspace", NUMBERING_KEY).also {
        if (it) {
            telemetry.log("workspace_create")
            telemetry.log("setup_save")
        }
    }
}

private class RegisterEdit(private val records: WorkspaceRecords) {
    val changes = linkedMapOf<String, JsonObject?>()
    private var history = records.history

    private inline fun <reified T : IdentifiedRecord> put(kind: String, record: T) {
        changes["$kind/${record.id}"] = StoreJson.encodeToJsonElement(record).jsonObject
    }

    fun put(record: CardRecord) = put("cards", record)
    fun put(record: ObjectRecord) = put("objects", record.copy(unknowns = null))
    fun put(record: PlaceRecord) = put("places", record)
    fun remove(record: ObjectRecord) { changes["objects/${record.id}"] = null }

    fun append(row: HistoryRecord) {
        history = appendHistory(history, row)
        put("history", row)
    }
}

private fun Core.editRegister(snapshot: Workspace, records: WorkspaceRecords, change: RegisterEdit.() -> Unit): Boolean {
    if (snapshot.record == null) return false
    val changes = RegisterEdit(records).apply(change).changes
    if (changes.isEmpty()) return false
    return save({ current ->
        if (current != snapshot) null
        else current.copy(domainRecords = (current.domainRecords - changes.keys) +
            changes.mapNotNull { (key, row) -> row?.let { key to it } })
    }, *changes.keys.toTypedArray())
}

private fun Core.history(id: String, action: String, old: String, new: String, at: String) =
    HistoryRecord(newId(), id, action, old, new, at)

internal fun Core.saveCard(
    transcript: String,
    photo: String? = null,
    donor: String? = null,
    reading: CardReading.Read? = null,
): CardRecord? {
    if (transcript.isBlank() || (photo != null && readCardPhoto(photo) == null)) return null
    val snapshot = workspace.value
    val at = now()
    val record = CardRecord(newId(), transcript, blankFields, !donor.isNullOrBlank(),
        if (reading != null) "read" else "new", if (reading != null) "device" else "typed",
        reading?.model, at, at, at, 1, photo_local_id = photo, donor_text = donor?.takeIf { it.isNotBlank() })
    return record.takeIf { editRegister(snapshot, snapshot.registerRecords()) { put(record) } }?.also {
        telemetry.log("card_add", mapOf("source" to if (photo == null) "typed" else "picture", "count_bucket" to "single"))
    }
}

internal fun Core.editCard(id: String, transcript: String, donor: String?): Boolean {
    if (transcript.isBlank()) return false
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val card = records.cards.find { it.id == id && it.state != APPROVED } ?: return false
    val marked = donor?.takeIf { it.isNotBlank() }
    if (card.transcript == transcript && card.donor_text == marked) return true
    val next = card.copy(transcript = transcript, fields = blankFields, donor_text = marked,
        donor_present = marked != null, updated_at = now())
    return editRegister(snapshot, records) { put(next) }.also {
        if (it && marked != card.donor_text && marked != null) telemetry.log("donor_line_mark")
    }
}

internal fun CardFields.checkedAgainst(transcript: String): CardFields = CardFields(
    checkField(transcript, number), checkField(transcript, object_name), checkField(transcript, date_received),
    checkField(transcript, description), checkField(transcript, location_note),
)

internal fun CardRecord.publicCard(): CardRecord {
    val clean = removeDonorLines(transcript, donor_text)
    return copy(transcript = clean, fields = fields.checkedAgainst(clean),
        donor_present = donor_present || !donor_text.isNullOrBlank())
}

internal fun cleanRegisterCard(row: JsonObject): JsonObject {
    if (row.stringValue("donor_text").isNullOrBlank()) return row
    val card = runCatching { StoreJson.decodeFromJsonElement<CardRecord>(row) }.getOrNull()
        ?: return JsonObject(row - setOf("transcript", "fields"))
    return StoreJson.encodeToJsonElement(card.publicCard()).jsonObject
}

internal fun isRegisterSyncReady(key: String, row: JsonObject?): Boolean = when {
    row == null -> true
    key.startsWith("cards/") -> row.stringValue("state") == APPROVED
    key.startsWith("objects/") -> row.stringValue("status") == APPROVED
    else -> true
}

internal data class CardApproval(val linkedObject: ObjectRecord)

internal fun Core.confirmCard(
    id: String,
    fields: CardFields,
    side: String? = null,
    model: String? = null,
): CardApproval? {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val card = records.cards.find { it.id == id && it.state != APPROVED } ?: return null
    val at = now()
    val visible = card.publicCard()
    val checked = fields.checkedAgainst(visible.transcript)
    if (checked != fields) return null
    val approved = visible.copy(fields = checked, state = APPROVED, side = side ?: card.side,
        model = if (side == null) card.model else model, at = at, updated_at = at)
    val name = checked.object_name.value.trim()
    val number = checked.number.value.trim()
    val description = checked.description.value.trim()
    if (cardApprovalIssue(checked) != null) return null
    val record = newObject(number, name, description, listOf(id), null, at, REVIEWED)
    val saved = editRegister(snapshot, records) {
        put(approved)
        append(history(id, "field_approve", card.state, APPROVED, at))
        put(record)
        append(history(record.id, "link_card", "", id, at))
    }
    if (!saved) return null
    telemetry.log("field_approve")
    return CardApproval(record)
}

internal fun Core.approveCard(id: String, fields: CardFields): ObjectRecord? =
    confirmCard(id, fields)?.linkedObject

internal fun cardApprovalIssue(fields: CardFields): String? =
    objectIssue(fields.number.value.trim(), fields.object_name.value.trim(), fields.description.value.trim())

private fun objectIssue(number: String, name: String, description: String): String? = when {
    number.exhibitLength() < RegisterRules.registerLimit("object_number_min") -> "missing_number"
    number.exhibitLength() > RegisterRules.registerLimit("object_number_max") -> "number_too_long"
    name.exhibitLength() < RegisterRules.registerLimit("object_name_min") -> "name_missing"
    name.exhibitLength() > RegisterRules.registerLimit("object_name_max") -> "name_too_long"
    description.exhibitLength() > RegisterRules.registerLimit("object_description_max") -> "description_too_long"
    else -> null
}

private fun Core.newObject(
    number: String, name: String, description: String, cards: List<String>, place: String?, at: String, status: String,
) = ObjectRecord(newId(), number, name, description,
    if (description.isEmpty()) "none" else if (status == APPROVED) APPROVED else DRAFT,
    status, cards, place, created_at = at, updated_at = at, revision = 1)

private fun Workspace.nextRevision(key: String, revision: Int): Int {
    if (key !in unsynced) return revision + 1
    val base = domainBases[key]?.get("revision")?.jsonPrimitive?.intOrNull
    return if (base == null) revision else maxOf(revision, base + 1)
}

internal data class ObjectApproval(val record: ObjectRecord? = null, val reason: String? = null)

internal fun Core.approveRegisterDescription(id: String, draft: DescriptionDraft): ObjectApproval {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val record = records.objects.find { it.id == id && it.status != DRAFT } ?: return ObjectApproval()
    val description = draft.text?.trim()?.takeIf(String::isNotEmpty) ?: return ObjectApproval()
    if (record.description != draft.previousDescription || record.description_state != draft.previousState ||
        records.descriptionFields(record) != draft.fields) return ObjectApproval(reason = "err.save")
    objectIssue(record.number, record.name, description)?.let { return ObjectApproval(reason = it) }
    val revision = snapshot.nextRevision("objects/$id", record.revision)
    if (revision > RegisterRules.registerLimit("object_revision_max")) return ObjectApproval(reason = "revision_limit")
    val at = now()
    val next = record.copy(description = description, description_state = APPROVED, status = APPROVED,
        updated_at = at, revision = revision)
    val saved = editRegister(snapshot, records) {
        put(next)
        append(history(id, "approve_description", record.description, description, at))
    }
    if (saved) telemetry.log("object_approve")
    return ObjectApproval(next.takeIf { saved })
}

internal fun Core.saveApprovedObject(
    id: String?,
    number: String,
    name: String,
    description: String,
    cardIds: List<String>? = null,
): ObjectApproval {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val previous = records.objects.find { it.id == id }
    if (id != null && previous == null) return ObjectApproval()
    val cards = cardIds ?: previous?.card_ids.orEmpty()
    if (cards.size > RegisterRules.registerLimit("object_card_ids_max") ||
        cards.any { cardId -> records.cards.none { it.id == cardId && it.state == APPROVED } }) return ObjectApproval()

    val donor = records.cards.mapNotNull { it.donor_text }.joinToString("\n")
    val cleanNumber = removeDonorLines(number.trim(), donor)
    val cleanName = removeDonorLines(name.trim(), donor)
    val cleanDescription = removeDonorLines(description.trim(), donor)
    objectIssue(cleanNumber, cleanName, cleanDescription)?.let { return ObjectApproval(reason = it) }
    if (records.objects.any { it.id != id && normalise(it.number) == normalise(cleanNumber) }) {
        return ObjectApproval(reason = "duplicate_in_file")
    }
    val at = now()
    val next = previous?.copy(number = cleanNumber, name = cleanName, description = cleanDescription,
        status = APPROVED, description_state = if (cleanDescription.isEmpty()) "none" else APPROVED,
        card_ids = cards.distinct(), updated_at = at,
        revision = snapshot.nextRevision("objects/$id", previous.revision))
        ?: newObject(cleanNumber, cleanName, cleanDescription, cards.distinct(), null, at, APPROVED)
    val updated = editRegister(snapshot, records) {
        put(next)
        append(history(next.id, "object_approve", previous?.status.orEmpty(), APPROVED, at))
        if (previous != null && previous.number != next.number) {
            append(history(next.id, "renumber", previous.number, next.number, at))
        }
        if (previous != null && previous.name != next.name) {
            append(history(next.id, "name", previous.name, next.name, at))
        }
        if (previous != null && previous.description != next.description) {
            append(history(next.id, "description", previous.description, next.description, at))
        }
        val oldCards = previous?.card_ids.orEmpty()
        for (removed in oldCards - next.card_ids.toSet()) {
            append(history(next.id, "link_card", removed, "", at))
        }
        for (added in next.card_ids - oldCards.toSet()) {
            append(history(next.id, "link_card", "", added, at))
        }
    }
    if (updated) telemetry.log("object_approve")
    return ObjectApproval(next.takeIf { updated })
}

internal fun Core.approveObject(id: String): Boolean {
    val record = registerRecords().objects.find { it.id == id } ?: return false
    return saveApprovedObject(id, record.number, record.name, record.description).record != null
}

internal fun Core.renumberObject(id: String, number: String): Boolean {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val record = records.objects.find { it.id == id } ?: return false
    val clean = number.trim()
    val marks = records.cards.mapNotNull { it.donor_text }.joinToString("\n")
    if (removeDonorLines(clean, marks) != clean || objectIssue(clean, record.name, record.description) != null ||
        records.objects.any { it.id != id && normalise(it.number) == normalise(clean) }) return false
    val at = now()
    val next = record.copy(number = clean, updated_at = at, revision = snapshot.nextRevision("objects/$id", record.revision))
    return editRegister(snapshot, records) {
        put(next)
        append(history(id, "renumber", record.number, clean, at))
    }.also { if (it) telemetry.log("duplicate_action", mapOf("action" to "renumber")) }
}

internal fun Core.keepDuplicates(ids: List<String>): Boolean {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val sorted = ids.distinct().sorted()
    if (sorted.size < 2 || sorted.any { id -> records.objects.none { it.id == id } }) return false
    val members = sorted.joinToString(",")
    if (members.exhibitLength() > RegisterRules.registerLimit("history_new_max")) return false
    return editRegister(snapshot, records) {
        append(history(sorted.first(), "keep", "", members, now()))
    }.also { if (it) telemetry.log("duplicate_action", mapOf("action" to "keep")) }
}

internal fun Core.mergeObjects(keepId: String, otherId: String): Boolean {
    if (keepId == otherId) return false
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val keep = records.objects.find { it.id == keepId } ?: return false
    val other = records.objects.find { it.id == otherId } ?: return false
    val cards = (keep.card_ids + other.card_ids).distinct()
    if (cards.size > RegisterRules.registerLimit("object_card_ids_max")) return false
    val at = now()
    val next = keep.copy(card_ids = cards, place_id = keep.place_id ?: other.place_id, status = REVIEWED,
        updated_at = at, revision = snapshot.nextRevision("objects/$keepId", keep.revision))
    return editRegister(snapshot, records) {
        put(next)
        remove(other)
        append(history(keepId, "merge", otherId, keepId, at))
    }.also { if (it) telemetry.log("duplicate_action", mapOf("action" to "merge")) }
}

internal fun Core.addPlace(label: String, parent: String? = null): PlaceRecord? {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val at = now()
    val clean = label.trim()
    if (records.cards.any { removeDonorLines(clean, it.donor_text) != clean }) return null
    val draft = PlaceRecord(newId(), clean, null, at, at, 1)
    val checked = movePlace(records.places + draft, draft.id, parent, at) as? PlaceMove ?: return null
    val place = checked.place.copy(revision = 1)
    return place.takeIf {
        editRegister(snapshot, records) {
            put(place)
            append(history(place.id, "place_add", "", place.label, at))
        }
    }?.also { telemetry.log("place_add") }
}

internal fun Core.moveRegisterObject(id: String, place: String?): String? {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val record = records.objects.find { it.id == id } ?: return "unknown_place"
    if (place == record.place_id) return null
    return when (val result = moveObject(record, records.places, place, newId(), now())) {
        is ObjectMove -> {
            val changed = result.objectRecord.copy(revision = snapshot.nextRevision("objects/$id", record.revision))
            if (!editRegister(snapshot, records) { put(changed); append(result.history) }) "setup.save_failed"
            else { telemetry.log("move"); null }
        }
        is MoveRefusal -> result.reason
        is PlaceMove -> error("Expected object move")
    }
}

internal fun Core.moveRegisterPlace(id: String, parent: String?): String? {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val prior = records.places.find { it.id == id } ?: return "unknown_place"
    if (prior.parent_id == parent) return null
    val at = now()
    return when (val result = movePlace(records.places, id, parent, at)) {
        is PlaceMove -> {
            val place = result.place.copy(revision = snapshot.nextRevision("places/$id", prior.revision))
            if (!editRegister(snapshot, records) {
                put(place)
                append(history(id, "move", prior.parent_id.orEmpty(), parent.orEmpty(), at))
            }) "setup.save_failed" else { telemetry.log("move"); null }
        }
        is MoveRefusal -> result.reason
        is ObjectMove -> error("Expected place move")
    }
}

internal fun Core.previewRegisterCsv(csv: String, columns: CsvColumns): CsvImport =
    importCsv(csv, columns, registerRecords().places)

internal fun Core.importRegisterCsv(csv: String, columns: CsvColumns): CsvImport? {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val preview = importCsv(csv, columns, records.places)
    if (preview.good.isEmpty()) return preview
    val at = now()
    val privateLines = records.cards.mapNotNull { it.donor_text }.joinToString("\n")
    if (preview.good.any { row ->
        listOf(row.number, row.name, row.description).any { removeDonorLines(it, privateLines) != it }
    }) return null
    val saved = editRegister(snapshot, records) {
        for (row in preview.good) {
            val record = newObject(row.number.trim(), row.name.trim(), row.description, emptyList(), row.place_id, at, DRAFT)
            put(record)
            append(history(record.id, "csv_import", "", record.number, at))
        }
    }
    return preview.takeIf { saved }?.also {
        telemetry.log("csv_import", mapOf("rows_bucket" to bucket(it.good.size), "bad_rows_bucket" to bucket(it.bad.size)))
    }
}

private fun bucket(count: Int): String = when (count) {
    0 -> "none"
    1 -> "single"
    in 2..5 -> "few"
    else -> "many"
}

internal fun Core.exportRegisterCsv(rows: List<ObjectRecord> = registerRecords().objects): String =
    exportCsv(rows, registerRecords().places).also { telemetry.log("export", mapOf("format" to "csv")) }

internal fun Core.exportRegisterJson(): String {
    val records = registerRecords()
    return exportJson(records.copy(cards = records.cards.filter { it.state == APPROVED }.map(CardRecord::publicCard)))
        .also { telemetry.log("export", mapOf("format" to "json")) }
}

