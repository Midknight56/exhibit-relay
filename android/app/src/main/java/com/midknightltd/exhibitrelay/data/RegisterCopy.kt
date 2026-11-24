package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.logic.Shared
import com.midknightltd.exhibitrelay.logic.stringValue
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

// The one saved copy format (shared/fixtures/copy/golden_copy.json), the same bytes on web, Android and iPhone:
// canonical JSON (keys sorted, no spaces), `sha256` taken over the same text without the sha256 member.
// It is written and read a picture at a time, so a copy near the 128 MB limit never sits in memory whole.

internal const val REGISTER_COPY_MAX = 128 * 1024 * 1024
internal const val COPY_FORMAT = "exhibit-relay-copy/1"
private const val SHA_MEMBER_BYTES = 78 // ,"sha256":"<64 hex>"
private const val OPEN_FOLDER = "work/copy-open"
private val base64Text = Regex("^[A-Za-z0-9+/]+={0,2}$")
private val shaText = Regex("^[0-9a-f]{64}$")

private val appId: String get() = (Shared.json("tables/app.json")["app_id"] as JsonPrimitive).content

internal class CopyTooBig : RuntimeException()

private class Row(val key: String, val value: JsonObject)

/** A picture: [base64] streams its text to the output. */
private class Picture(val key: String, val type: String, val base64: (OutputStream) -> Unit)

private class CopyParts(
    val app: String,
    val madeOn: String,
    val workspace: JsonElement,
    val records: List<Row>?,
    val drafts: List<Row>,
    val pictures: List<Picture>,
)

/** Keys sorted the way JavaScript sorts them (UTF-16 code units), as `canonical` in web/src/data/journal.ts. */
internal fun canonicalJson(element: JsonElement): String = sorted(element).toString()

private fun sorted(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> JsonObject(element.toSortedMap().mapValues { sorted(it.value) })
    is JsonArray -> JsonArray(element.map(::sorted))
    else -> element
}

private fun quoted(text: String) = JsonPrimitive(text).toString()

private fun writeCopy(out: OutputStream, parts: CopyParts, sha256: String?) {
    fun w(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
    fun rows(list: List<Row>) = list.forEachIndexed { index, row ->
        if (index > 0) w(",")
        w("""{"key":${quoted(row.key)},"value":${canonicalJson(row.value)}}""")
    }
    w("""{"app":${quoted(parts.app)},"format":${quoted(COPY_FORMAT)},"made_on":${quoted(parts.madeOn)}""")
    if (parts.records != null) {
        w(""","register":{"drafts":[""")
        rows(parts.drafts)
        w("""],"pictures":[""")
        parts.pictures.forEachIndexed { index, picture ->
            if (index > 0) w(",")
            w("""{"key":${quoted(picture.key)},"value":{"base64":"""")
            picture.base64(out)
            w("""","type":${quoted(picture.type)}}}""")
        }
        w("""],"records":[""")
        rows(parts.records)
        w("]}")
    }
    if (sha256 != null) w(""","sha256":${quoted(sha256)}""")
    w(""","workspace":${canonicalJson(parts.workspace)}}""")
}

private class CountingDigest(private val digest: MessageDigest) : OutputStream() {
    var count = 0L
    override fun write(b: Int) { digest.update(b.toByte()); count++ }
    override fun write(b: ByteArray, off: Int, len: Int) { digest.update(b, off, len); count += len }
}

private fun hashOf(parts: CopyParts): Pair<String, Long> {
    val digest = MessageDigest.getInstance("SHA-256")
    val sink = CountingDigest(digest)
    writeCopy(sink, parts, null)
    return digest.digest().joinToString("") { "%02x".format(it) } to sink.count
}

private fun pictureType(bytes: ByteArray): String =
    if (bytes.size >= 4 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
        bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()) "image/png" else "image/jpeg"

private fun isDraftCard(key: String, row: JsonObject) =
    key.startsWith("cards/") && row.stringValue("state") != "approved"

/** Writes the current workspace as a copy: a first pass takes the hash and size, the second writes the file. */
internal fun Core.writeCopy(out: OutputStream, madeOn: String) {
    val current = workspace.value
    val record = current.record
    val workspaceJson = record?.let { StoreJson.encodeToJsonElement(WorkspaceRecord.serializer(), it) } ?: JsonNull
    val rows = if (record == null) emptyMap() else current.domainRecords
    val root = "workspaces/${record?.id}"
    val records = rows.filter { (key, row) -> !isDraftCard(key, row) }.map { Row("$root/${it.key}", it.value) }
        .sortedBy { it.key }
    val drafts = rows.filter { (key, row) -> isDraftCard(key, row) }.map { Row("draft:$root/${it.key}", it.value) }
        .sortedBy { it.key }
    var encoded = 0L
    val pictures = rows.values.mapNotNull { (it["photo_local_id"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        .distinct().mapNotNull { id ->
            val bytes = readCardPhoto(id) ?: return@mapNotNull null
            encoded += (bytes.size + 2L) / 3 * 4
            if (encoded > REGISTER_COPY_MAX) throw CopyTooBig()
            Picture("picture:$id", pictureType(bytes)) { out ->
                out.write(Base64.getEncoder().encode(checkNotNull(readCardPhoto(id))))
            }
        }.sortedBy { it.key }
    val parts = CopyParts(appId, madeOn, workspaceJson, if (rows.isEmpty()) null else records, drafts, pictures)
    val (sha, size) = hashOf(parts)
    if (size + SHA_MEMBER_BYTES > REGISTER_COPY_MAX) throw CopyTooBig()
    val buffered = out.buffered(64 * 1024)
    writeCopy(buffered, parts, sha)
    buffered.flush()
}

/** Counts bytes read and stops past the limit, so a copy of unknown size is capped too. */
private class CappedInput(input: InputStream, private val limit: Long) : java.io.FilterInputStream(input) {
    private var count = 0L
    override fun read(): Int = super.read().also { if (it >= 0 && ++count > limit) throw CopyTooBig() }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
        if (it > 0) { count += it; if (count > limit) throw CopyTooBig() }
    }
}

private class OpenedPicture(val key: String, val type: String, val path: String)

private class OpenedCopy(
    val format: String, val app: String, val madeOn: String, val sha256: String,
    val workspace: JsonElement, val records: List<Row>?, val drafts: List<Row>, val pictures: List<OpenedPicture>,
)

private fun bad(): Nothing = throw IllegalArgumentException("bad copy")

private fun CopyJsonReader.element(): JsonElement = when (peek()) {
    CopyJsonReader.Token.BEGIN_OBJECT -> {
        val map = LinkedHashMap<String, JsonElement>()
        beginObject()
        while (hasNext()) { val name = nextName(); if (map.put(name, element()) != null) bad() }
        endObject()
        JsonObject(map)
    }
    CopyJsonReader.Token.BEGIN_ARRAY -> {
        val list = mutableListOf<JsonElement>()
        beginArray(); while (hasNext()) list += element(); endArray()
        JsonArray(list)
    }
    CopyJsonReader.Token.STRING -> JsonPrimitive(nextString())
    CopyJsonReader.Token.NUMBER -> JsonPrimitive(nextString().toLongOrNull() ?: bad())
    CopyJsonReader.Token.BOOLEAN -> JsonPrimitive(nextBoolean())
    CopyJsonReader.Token.NULL -> { nextNull(); JsonNull }
    else -> bad()
}

private fun CopyJsonReader.string(): String = if (peek() == CopyJsonReader.Token.STRING) nextString() else bad()

private inline fun CopyJsonReader.members(names: Set<String>, read: (String) -> Unit) {
    if (peek() != CopyJsonReader.Token.BEGIN_OBJECT) bad()
    val seen = mutableSetOf<String>()
    beginObject()
    while (hasNext()) { val name = nextName(); if (name !in names || !seen.add(name)) bad(); read(name) }
    endObject()
    if (seen != names) bad()
}

private inline fun CopyJsonReader.items(read: () -> Unit) {
    if (peek() != CopyJsonReader.Token.BEGIN_ARRAY) bad()
    beginArray(); while (hasNext()) read(); endArray()
}

private fun CopyJsonReader.rows(): List<Row> {
    val out = mutableListOf<Row>()
    items {
        var key = ""; var value: JsonObject? = null
        members(setOf("key", "value")) { if (it == "key") key = string() else value = element() as? JsonObject ?: bad() }
        out += Row(key, checkNotNull(value))
    }
    return out
}

private fun Core.readOpened(input: InputStream, temp: MutableList<String>): OpenedCopy {
    val reader = CopyJsonReader(InputStreamReader(input, Charsets.UTF_8))
    var format = ""; var app = ""; var madeOn = ""; var sha = ""
    var workspaceJson: JsonElement = JsonNull
    var records: List<Row>? = null; var drafts = emptyList<Row>(); val pictures = mutableListOf<OpenedPicture>()
    val names = mutableSetOf<String>()
    if (reader.peek() != CopyJsonReader.Token.BEGIN_OBJECT) bad()
    reader.beginObject()
    while (reader.hasNext()) {
        val name = reader.nextName()
        if (!names.add(name)) bad()
        when (name) {
            "format" -> format = reader.string()
            "app" -> app = reader.string()
            "made_on" -> madeOn = reader.string()
            "sha256" -> sha = reader.string()
            "workspace" -> workspaceJson = reader.element()
            "register" -> reader.members(setOf("records", "drafts", "pictures")) { part ->
                when (part) {
                    "records" -> records = reader.rows()
                    "drafts" -> drafts = reader.rows()
                    else -> reader.items {
                        var key = ""; var type = ""; var path = ""
                        reader.members(setOf("key", "value")) { member ->
                            if (member == "key") key = reader.string()
                            else reader.members(setOf("type", "base64")) { field ->
                                if (field == "type") type = reader.string() else {
                                    val text = reader.string()
                                    if (text.isEmpty() || text.length % 4 != 0 || text.length > (CARD_PHOTO_MAX + 2) / 3 * 4 ||
                                        !base64Text.matches(text)) bad()
                                    path = "$OPEN_FOLDER/${newId()}"
                                    temp += path
                                    env.store.putFile(path, text.toByteArray(Charsets.US_ASCII))
                                }
                            }
                        }
                        pictures += OpenedPicture(key, type, path)
                    }
                }
            }
            else -> bad()
        }
    }
    reader.endObject()
    if (reader.peek() != CopyJsonReader.Token.END_DOCUMENT) bad()
    if (names != setOf("format", "app", "made_on", "sha256", "workspace") + (if (records != null) setOf("register") else emptySet())) bad()
    return OpenedCopy(format, app, madeOn, sha, workspaceJson, records, drafts, pictures)
}

/** Opens a copy into the archive and returns its key, or throws ([CopyTooBig] past the limit). */
internal fun Core.openCopy(open: () -> InputStream, archive: (Workspace) -> String): Pair<String, String> {
    val temp = mutableListOf<String>()
    try {
        val copy = open().use { readOpened(CappedInput(it, REGISTER_COPY_MAX.toLong()), temp) }
        if (copy.format != COPY_FORMAT || copy.app != appId || !shaText.matches(copy.sha256)) bad()
        java.time.Instant.parse(copy.madeOn)
        val record = when (val w = copy.workspace) {
            is JsonNull -> null
            is JsonObject -> decodeWorkspaceRecord(w) ?: bad()
            else -> bad()
        }
        val parts = CopyParts(copy.app, copy.madeOn, copy.workspace, copy.records, copy.drafts, copy.pictures.map { p ->
            Picture(p.key, p.type) { out -> out.write(checkNotNull(env.store.getFile(p.path))) }
        })
        if (hashOf(parts).first != copy.sha256) bad()
        record ?: bad()

        val root = "workspaces/${record.id}/"
        val rows = LinkedHashMap<String, JsonObject>()
        for (row in copy.records.orEmpty()) {
            if (!row.key.startsWith(root)) bad()
            val key = row.key.removePrefix(root)
            if (isDraftCard(key, row.value) || rows.put(key, row.value) != null) bad()
        }
        for (row in copy.drafts) {
            if (!row.key.startsWith("draft:${root}cards/")) bad()
            val key = row.key.removePrefix("draft:$root")
            if (!isDraftCard(key, row.value) || rows.put(key, row.value) != null) bad()
        }
        checkRegisterRows(record.id, rows)
        val referenced = rows.values.mapNotNull { (it["photo_local_id"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            .toSet()
        val pictures = copy.pictures.map { p ->
            val id = p.key.removePrefix("picture:")
            if (!p.key.startsWith("picture:") || id !in referenced || photoPath(id) == null ||
                p.type !in setOf("image/png", "image/jpeg")) bad()
            id to p.path
        }
        if (pictures.map { it.first }.toSet().size != pictures.size) bad()
        val restored = Workspace(record = record, tourDone = true, domainRecords = rows, unsynced = rows.keys)
        return importRegisterPictures(pictures) { archive(restored) } to copy.madeOn.take(10)
    } finally {
        temp.forEach(env.store::deleteFile)
    }
}

private fun Core.checkRegisterRows(workspaceId: String, rows: Map<String, JsonObject>) {
    val domain = DomainSync.config()
    for ((key, row) in rows) {
        val target = domain.target("users/device/workspaces/$workspaceId/$key") ?: bad()
        val schema = (target.collection ?: bad()).schema
        if (target.id != (row["id"] as? JsonPrimitive)?.content || !guard.check(schema, row).ok) bad()
        if (!domain.allows(target, domain.body(target, row))) bad()
    }
    val records = Workspace(domainRecords = rows).registerRecords()
    val cards = records.cards.mapTo(mutableSetOf()) { it.id }
    val places = records.places.mapTo(mutableSetOf()) { it.id }
    if (!records.objects.all { row -> row.card_ids.all { it in cards } && (row.place_id == null || row.place_id in places) }) bad()
    // PlaceMove also checks references. Validate with the existing rule at the stored revision.
    for (place in records.places) if (!movePlaceForCopy(records, place)) bad()
}

private fun movePlaceForCopy(records: com.midknightltd.exhibitrelay.logic.WorkspaceRecords,
    place: com.midknightltd.exhibitrelay.logic.PlaceRecord): Boolean =
    com.midknightltd.exhibitrelay.logic.movePlace(
        records.places.map { if (it.id == place.id) it.copy(revision = 1) else it },
        place.id, place.parent_id, place.updated_at,
    ).ok

/** Decodes each picture from its saved text one at a time; a failure removes the pictures this open added. */
private fun Core.importRegisterPictures(pictures: List<Pair<String, String>>, archive: () -> String): String {
    val written = mutableListOf<String>()
    try {
        for ((id, path) in pictures) {
            val bytes = Base64.getDecoder().decode(checkNotNull(env.store.getFile(path)))
            if (bytes.size !in 1..CARD_PHOTO_MAX) bad()
            val prior = readCardPhoto(id)
            if (prior != null) { if (!prior.contentEquals(bytes)) bad(); continue }
            env.store.putFile(checkNotNull(photoPath(id)), bytes)
            written += id
        }
        return archive()
    } catch (error: Throwable) {
        written.forEach(::removeCardPhoto)
        throw error
    }
}
