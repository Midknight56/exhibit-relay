package com.midknightltd.exhibitrelay.data

import android.graphics.Bitmap
import com.midknightltd.exhibitrelay.logic.*
import com.midknightltd.hybridkit.ai.Feature
import com.midknightltd.hybridkit.ai.flatSchemaText
import com.midknightltd.hybridkit.ai.KitPrompt
import com.midknightltd.hybridkit.ai.RunResult
import com.midknightltd.hybridkit.core.FailureKind
import com.midknightltd.hybridkit.core.KitFailure
import com.midknightltd.hybridkit.core.Mode
import com.midknightltd.hybridkit.core.Side
import com.midknightltd.hybridkit.guard.SalvageResult
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.preview.Payload
import com.midknightltd.hybridkit.preview.PersonalDataLeak
import com.midknightltd.hybridkit.queue.CloudJob
import com.midknightltd.hybridkit.queue.HandlerResult
import com.midknightltd.hybridkit.queue.JobStatus
import com.midknightltd.hybridkit.text.plainAnswer
import java.security.MessageDigest
import kotlinx.serialization.json.*

internal const val F1 = "f1_card_text"
internal const val F2 = "f2_fields"
internal const val F4 = "f4_description"
internal const val F5 = "f5_pairs"

// The shell also supports static features. These four use the current core's config.
val AppFeatures: List<Feature> = emptyList()

internal fun Core.registerRegisterFeatures() {
    val light = { config.models("cloud_models_light") }
    val heavy = { config.models("cloud_models_heavy") }
    router.register(Feature(F1, Mode.ONLY_ON_DEVICE, { emptyList() }, answerSchema = answerShape(F1), deviceAnswerTokens = 512))
    router.register(Feature(F2, Mode.PREFER_ON_DEVICE, light, answerSchema = answerShape(F2), deviceAnswerTokens = 512, deviceSalvage = true))
    router.register(Feature(F4, Mode.PREFER_IN_CLOUD, heavy, cloudTimeoutMs = 120_000,
        answerSchema = answerShape(F4), deviceAnswerTokens = 256, deviceSalvage = true))
    router.register(Feature(F5, Mode.ONLY_IN_CLOUD, heavy, cloudTimeoutMs = 120_000, answerSchema = answerShape(F5)))
    whatGoesUp.canRememberFor = { false }
}

internal suspend fun Core.resumeRegisterQueue() {
    queue.register(F5) { job, _ -> runBatch(job) }
    if (online && cloudOpen() && inFront.value) queue.runDue(true)
}

private fun answerSchemaFile(id: String) = "ai/$id.schema.json"

private fun schema(id: String) = Shared.text("schemas/${answerSchemaFile(id)}")

/** The cloud gets a flattened answer schema. Phone prompts carry no schema: the phone model copied it back. */
private fun answerShape(id: String): String = runCatching { flatAnswerShape(id) }.getOrElse { schema(id) }

// A shared file set with a missing link target (a test's cut down tables) keeps the raw text; CloudSchemaTest checks that
// every registered schema is flat in the real app.
private fun flatAnswerShape(id: String): String =
    flatSchemaText(answerSchemaFile(id)) { Shared.text("schemas/$it") }

private val slot = Regex("""\{([a-z_]+)\}""")

private fun prompt(id: String, vararg fields: Pair<String, String>): String {
    val values = fields.toMap()
    return slot.replace(Shared.text("prompts/$id.txt")) { values.getValue(it.groupValues[1]) }.trim()
}

private fun Core.parseAnswer(result: RunResult<String>, id: String, side: Side): JsonElement {
    val reply = (result as? RunResult.Ok)?.reply ?: return JsonNull
    if (reply.side != side) return JsonNull
    return guard.shape(answerSchemaFile(id), reply.text) ?: JsonNull
}

private fun Core.repairDeviceAnswer(result: RunResult<String>, id: String, schema: String): SalvageResult.Ok? {
    val reply = (result as? RunResult.Ok)?.reply ?: return null
    if (reply.side != Side.DEVICE || !router.feature(id).deviceSalvage) return null
    val parsed = guard.shape(schema, reply.text) ?: return null
    return guard.salvageDeviceAnswer(schema, parsed) as? SalvageResult.Ok
}

/** A phone model read, at temperature 0. The cloud keeps the feature's own setting, so it is put back after. */
private suspend fun Core.onDevice(id: String, text: String, image: Bitmap? = null, imageBytes: Int = 0): RunResult<String> {
    val usual = router.feature(id)
    router.register(usual.copy(temperature = 0f))
    return try {
        router.text(id, KitPrompt(text, image, imageBytes), Side.DEVICE)
    } finally {
        router.register(usual)
    }
}

/** The phone model copied a shape's own words back: "<every word on the card>". */
private val copiedShape = Regex("<(every word on the card|one or two plain sentences)>")

private fun Core.canSend(payload: Payload): Boolean =
    cloudOpen() && inFront.value && whatGoesUp.deny.findings(payload).isEmpty()

private suspend fun Core.approvePayload(payload: Payload, offerCloudHelp: Boolean = false): Boolean {
    // The card sheet can collect Cloud help and eligibility before Send. The release and privacy checks still apply.
    val canAsk = offerCloudHelp && inFront.value && config.cloudOn(true) && allowedListMatches()
    if (!canAsk && !canSend(payload)) return false
    return try {
        whatGoesUp.ask(payload, alwaysAsk = true) == Decision.SEND && canSend(payload)
    } catch (_: PersonalDataLeak) {
        false
    }
}

sealed interface CardReading {
    data class Read(val text: String, val model: String?) : CardReading
    data class Type(val reason: String) : CardReading
}

internal suspend fun Core.readCardPicture(image: Bitmap, size: Int = image.byteCount): CardReading {
    if (!deviceReady) return CardReading.Type("capture.model_missing")
    val result = onDevice(F1, prompt("${F1}_device"), image, size)
    val answer = checkF1(parseAnswer(result, F1, Side.DEVICE)) as? JsonObject
    val text = (answer?.get("proposal") as? JsonObject)?.stringValue("text")?.takeUnless(copiedShape::containsMatchIn)
    telemetry.log("card_read", mapOf("side" to "device", "outcome" to if (text == null) "refused" else "read"))
    if (text == null) return CardReading.Type("reason.picture_refused")
    return CardReading.Read(text, (result as? RunResult.Ok)?.reply?.deviceModelName)
}

internal data class FieldProposal(
    val fields: CardFields, val side: String, val model: String?, val refused: List<String> = emptyList(),
)

internal suspend fun Core.proposeCardFields(id: String): FieldProposal? {
    val ws = workspace.value
    val records = ws.registerRecords()
    val card = records.cards.find { it.id == id && it.state != "approved" } ?: return null
    val donor = records.cards.mapNotNull { it.donor_text }.joinToString("\n")
    fun unchanged(): Boolean = workspace.value.record?.id == ws.record?.id &&
        workspace.value.domainRecords["cards/$id"] == ws.domainRecords["cards/$id"]
    fun checked(run: RunResult<String>, transcript: String, side: Side): FieldProposal? {
        if (!unchanged()) return null
        val reply = (run as? RunResult.Ok)?.reply ?: return null
        val device = if (side == Side.DEVICE) {
            val repair = repairDeviceAnswer(run, F2, "ai/f2_fields_device.schema.json") ?: return null
            val answer = repair.value as? JsonObject ?: return null
            checkDeviceCardFields(answer, transcript, repair.leftOut.map { it.path.substringAfter('/').substringBefore('/') })
        } else null
        val cloud = if (device == null) parseAnswer(run, F2, side) as? JsonObject else null
        val answer = device?.fields ?: checkF2(cloud ?: JsonNull, transcript)
        val proposed = StoreJson.decodeFromJsonElement<CardFields>(answer)
        val date = proposed.date_received
        val fields = if (checkField(transcript, date) == date) proposed
            else proposed.copy(date_received = date.copy(value = date.quote))
        val cloudNumber = (cloud?.get("number") as? JsonObject)?.stringValue("value")
        val refused = device?.refused ?: if (!cloudNumber.isNullOrBlank() && fields.number.value.isBlank()) {
            listOf("number")
        } else emptyList()
        if (fields == blankFields && refused.isEmpty()) return null
        return FieldProposal(fields, if (side == Side.CLOUD) "cloud" else "device", reply.cloudModel ?: reply.deviceModelName, refused)
    }

    val clean = removeDonorLines(card.transcript, donor)
    if (clean.isBlank()) return null
    if (deviceReady) {
        val device = onDevice(F2, prompt("${F2}_device", "transcript" to JsonPrimitive(clean).toString()))
        if (device is RunResult.Ok) return checked(device, clean, Side.DEVICE)
        if (device is RunResult.Failed && device.failure.kind == FailureKind.BAD_OUTPUT) return null
    }
    if (!online || !unchanged()) return null

    // Preview the exact cleaned body. The affirmative action is required separately before sending it.
    val body = cloudBody("F2", buildJsonObject {
        put("consent", true)
        put("transcript", card.transcript)
        put("donor_text", donor)
    })
    val payload = Payload(F2, prompt(F2, "transcript" to body.getValue("transcript").toString()))
    if (!approvePayload(payload, offerCloudHelp = true) || !online || !unchanged()) return null
    val currentDonor = registerRecords().cards.mapNotNull { it.donor_text }.joinToString("\n")
    if (removeDonorLines(card.transcript, currentDonor) != clean) return null
    return checked(router.text(F2, KitPrompt(payload.text), Side.CLOUD), clean, Side.CLOUD)
}

internal suspend fun Core.proposeFields(id: String): CardFields? = proposeCardFields(id)?.fields

internal fun WorkspaceRecords.descriptionFields(record: ObjectRecord): ApprovedFields {
    val linked = cards.filter { it.state == "approved" && it.id in record.card_ids }.map(CardRecord::publicCard)
    val donor = cards.mapNotNull { it.donor_text }.joinToString("\n")
    fun clean(value: String) = removeDonorLines(value, donor)
    return ApprovedFields(
        clean(record.number), clean(record.name), clean(linked.firstNotNullOfOrNull {
            it.fields.date_received.value.takeIf(String::isNotBlank)
        }.orEmpty()), clean(record.description), clean(linked.firstNotNullOfOrNull {
            it.fields.location_note.value.takeIf(String::isNotBlank)
        }.orEmpty()),
    )
}

/** The model's draft as plain words, before it is checked, shown and saved. */
private fun JsonElement.plainDraft(): JsonElement {
    val row = this as? JsonObject ?: return this
    val draft = row.stringValue("draft") ?: return this
    return JsonObject(row + ("draft" to JsonPrimitive(plainAnswer(draft))))
}

@kotlinx.serialization.Serializable
internal data class DescriptionDraft(
    val text: String? = null,
    val reason: String? = null,
    val side: String? = null,
    val fields: ApprovedFields? = null,
    val previousDescription: String? = null,
    val previousState: String? = null,
)

internal suspend fun Core.draftRegisterDescription(id: String): DescriptionDraft {
    val snapshot = workspace.value
    val records = snapshot.registerRecords()
    val record = records.objects.find { it.id == id && it.status != "draft" }
        ?: return DescriptionDraft(reason = "invalid_answer")
    val fields = records.descriptionFields(record)
    fun unchanged(): Boolean {
        val current = workspace.value
        val rows = current.registerRecords()
        val latest = rows.objects.find { it.id == id && it.status != "draft" } ?: return false
        return current.record?.id == snapshot.record?.id && rows.descriptionFields(latest) == fields &&
            latest.description == record.description && latest.description_state == record.description_state
    }
    val body = cloudBody("F4", StoreJson.encodeToJsonElement(fields).jsonObject)
    val payload = Payload(F4, prompt(F4, "fields" to body.toString()))
    val cloud = if (online && approvePayload(payload) && online && unchanged()) {
        router.text(F4, KitPrompt(payload.text), Side.CLOUD)
    } else null
    val answer = if (cloud is RunResult.Ok) {
        parseAnswer(cloud, F4, Side.CLOUD)
    } else if (deviceReady && unchanged()) {
        repairDeviceAnswer(onDevice(F4, payload.text + "\n" + prompt("${F4}_shape")),
            F4, answerSchemaFile(F4))?.value ?: JsonNull
    } else if (unchanged() && gate.state.value != com.midknightltd.hybridkit.gate.GateState.Missing) {
        return DescriptionDraft(reason = "gate.missing")
    } else JsonNull
    if (!unchanged()) return DescriptionDraft(reason = "invalid_answer")
    val checked = if (cloud is RunResult.Ok) checkF4(answer.plainDraft(), fields)
        else checkDeviceDraft(answer.plainDraft(), fields)
    val text = checked.stringValue("draft")
    val donor = registerRecords().cards.mapNotNull { it.donor_text }.joinToString("\n")
    val safe = text?.takeIf {
        removeDonorLines(it, donor) == it && (cloud !is RunResult.Ok || !containsDraftNumber(it)) &&
            !copiedShape.containsMatchIn(it)
    }
    telemetry.log("description_draft", mapOf("outcome" to if (safe == null) "refused" else "kept"))
    return DescriptionDraft(safe, if (safe == null) checked.stringValue("reason") ?: "invalid_answer" else null,
        side = if (safe == null) null else if (cloud is RunResult.Ok) "cloud" else "device",
        fields = fields, previousDescription = record.description, previousState = record.description_state)
}

private data class Batch(
    val workspace: String,
    val records: List<BatchRecord>,
    val localIds: Map<String, String>,
    val prompt: String,
)

// The service needs only a reference within the batch. Letters also keep a run of UUID digits
// from looking like a phone number to the payload scanner.
private fun pairReference(id: String): String = buildString {
    val digest = MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
    for (byte in digest) {
        append('a' + ((byte.toInt() and 0xff) shr 4))
        append('a' + (byte.toInt() and 0x0f))
    }
}

private fun Core.batch(snapshot: Workspace = workspace.value, rows: WorkspaceRecords = snapshot.registerRecords()): Batch? {
    val id = snapshot.record?.id ?: return null
    val max = RegisterRules.aiLimit("batch_max")
    val limit = (env.configValue("batch_max") ?: defaults["batch_max"])?.toIntOrNull()?.coerceIn(0, max) ?: max
    val donor = rows.cards.mapNotNull { it.donor_text }.joinToString("\n")
    val entries = rows.objects.asSequence().filter { it.status == "approved" }.sortedBy { it.id }
        .map { obj ->
            obj.id to BatchRecord(pairReference(obj.id), removeDonorLines(obj.number, donor), removeDonorLines(obj.name, donor),
                removeDonorLines(obj.description, donor))
        }.filter { (_, entry) -> entry.number.isNotBlank() && entry.name.isNotBlank() }.take(limit).toList()
    val records = entries.map { it.second }
    if (records.size < 2) return null
    val body = cloudBody("F5", buildJsonObject { put("records", StoreJson.encodeToJsonElement(records)) })
    return Batch(id, records, entries.associate { (local, sent) -> sent.id to local },
        prompt(F5, "records" to body.getValue("records").toString()))
}

internal suspend fun Core.compareBatch(): String? {
    val batch = batch() ?: return null
    if (!approvePayload(Payload(F5, batch.prompt)) || batch() != batch) return null
    val job = queue.enqueue(F5, payload = batch.prompt, payloadRef = batch.workspace, approved = true)
    resumeRegisterQueue()
    return job.id
}

private suspend fun Core.runBatch(job: CloudJob): HandlerResult {
    if (!job.approved) return HandlerResult.Fail("pairs_refused")
    if (!online || !cloudOpen() || !inFront.value) return HandlerResult.Retry(KitFailure(FailureKind.OFFLINE))
    val batch = batch() ?: return HandlerResult.Fail("pairs_refused")
    if (job.payloadRef != batch.workspace || job.payload != batch.prompt ||
        !canSend(Payload(F5, batch.prompt))) return HandlerResult.Fail("pairs_refused")
    val result = router.text(F5, KitPrompt(batch.prompt), Side.CLOUD)
    if (result is RunResult.Failed) return HandlerResult.Retry(result.failure)
    if (batch() != batch) return HandlerResult.Fail("pairs_refused")
    val raw = parseAnswer(result, F5, Side.CLOUD)
    if (raw !is JsonObject || raw["pairs"] !is JsonArray) return HandlerResult.Fail("pairs_refused")
    return HandlerResult.Done(checkF5(raw, batch.records).toString())
}

internal data class RegisterPair(val a: String, val b: String, val left: String, val right: String)

internal fun Core.registerPairs(jobs: List<CloudJob>, snapshot: Workspace = workspace.value): List<RegisterPair> {
    val rows = snapshot.registerRecords()
    val batch = batch(snapshot, rows) ?: return emptyList()
    val kept = rows.history.filter { it.action == "keep" }.map { it.new }.toSet()
    val answer = jobs.filter {
        it.kind == F5 && it.status == JobStatus.DONE && it.payloadRef == batch.workspace && it.payload == batch.prompt
    }.maxByOrNull { it.updatedAt }?.result ?: return emptyList()
    val pairs = (runCatching { StoreJson.parseToJsonElement(answer) }.getOrNull() as? JsonObject)
        ?.get("pairs") as? JsonArray ?: return emptyList()
    return pairs.mapNotNull { value ->
        val pair = value as? JsonObject ?: return@mapNotNull null
        val a = pair.stringValue("a")?.let(batch.localIds::get) ?: return@mapNotNull null
        val b = pair.stringValue("b")?.let(batch.localIds::get) ?: return@mapNotNull null
        val left = pair.stringValue("quote_a") ?: return@mapNotNull null
        val right = pair.stringValue("quote_b") ?: return@mapNotNull null
        if (listOf(a, b).sorted().joinToString(",") in kept) null else RegisterPair(a, b, left, right)
    }.distinctBy { listOf(it.a, it.b).sorted() }
}

const val MODEL_TEST = "model_test"

internal fun Core.registerModelTest() {
    router.register(Feature(MODEL_TEST, Mode.ONLY_ON_DEVICE, { config.models("cloud_models_light") }))
}

fun featureCode(id: String): String = id

fun Core.cloudOpen(): Boolean = config.cloudOn(cloudHelpPasses())

fun Core.grantText(feature: String) {
    savePrivate { private ->
        val consent = private.consent ?: Consent(updatedAt = now())
        private.copy(consent = consent.copy(textFeatures = (consent.textFeatures + feature).distinct(), updatedAt = now()))
    }
}

sealed interface TryOut {
    data class Answer(val text: String, val side: Side, val ms: Long) : TryOut
    data class Error(val kind: FailureKind) : TryOut
}

private fun RunResult<String>.toTryOut(): TryOut = when (this) {
    is RunResult.Ok -> TryOut.Answer(reply.text, reply.side, reply.ms)
    is RunResult.Failed -> TryOut.Error(failure.kind)
}

suspend fun Core.tryDevice(promptText: String): TryOut =
    router.text(MODEL_TEST, KitPrompt(promptText), Side.DEVICE).toTryOut()

suspend fun Core.tryCloud(promptText: String): TryOut? {
    if (!cloudOpen() || !online) return null
    val decision = try {
        whatGoesUp.ask(Payload(MODEL_TEST, promptText), alwaysAsk = true)
    } catch (_: PersonalDataLeak) {
        return null
    }
    if (decision != Decision.SEND || !cloudOpen() || !online) return null
    return router.text(MODEL_TEST, KitPrompt(promptText), Side.CLOUD).toTryOut()
}

fun Core.modelKeyOf(feature: String): String =
    if ((runCatching { router.feature(feature).cloudTimeoutMs }.getOrNull() ?: 0L) >= 120_000L)
        "cloud_models_heavy"
    else "cloud_models_light"
