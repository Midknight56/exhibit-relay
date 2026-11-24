package com.midknightltd.exhibitrelay.data

import java.io.InputStream
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

private const val COPY_MAX = REGISTER_COPY_MAX
private val archiveKey = Regex("workspace-[a-f0-9-]{36}")
private const val COPY_FORMAT = "exhibit-relay-copy/1"

@Serializable
private data class SavedCopy(
    val format: String,
    @SerialName("made_on") val madeOn: String,
    val record: WorkspaceRecord? = null,
    val register: RegisterCopy? = null,
    val sha256: String? = null,
)

fun Core.buildCopy(): ByteArray {
    val current = workspace.value
    val date = today()
    val record = current.record
    val register = record?.let { buildRegisterCopy(current) }
    val sha256 = if (record != null && register != null) registerCopyHash(record, date, register) else null
    return StoreJson.encodeToString(SavedCopy.serializer(), SavedCopy(COPY_FORMAT, date, record, register, sha256))
        .toByteArray().also {
            require(it.size <= COPY_MAX)
            telemetry.log("copy_save")
        }
}

internal fun decodeWorkspaceRecord(data: JsonObject): WorkspaceRecord? {
    val shaped = CloudShape.shape("workspace", data) as? CloudShape.Result.Ok ?: return null
    if (shaped.data != data) return null
    return runCatching { StoreJson.decodeFromJsonElement(WorkspaceRecord.serializer(), data) }.getOrNull()
}

sealed interface RestoreOut {
    data class Ready(val name: String, val madeOn: String, val count: Int) : RestoreOut
    data object Bad : RestoreOut
    data object TooBig : RestoreOut
}

fun Core.restoreCopy(size: Long, open: () -> InputStream): RestoreOut = logged("archive", mapOf("action" to "restore"), {
    if (it is RestoreOut.Ready) "success" else "failed"
}) {
    telemetry.log("restore_start")
    val result = restoreCopyData(size, open)
    telemetry.log("restore_end", mapOf("ok" to if (result is RestoreOut.Ready) "1" else "0"))
    result
}

private fun Core.restoreCopyData(size: Long, open: () -> InputStream): RestoreOut {
    if (size > COPY_MAX) return RestoreOut.TooBig
    return runCatching {
        val bytes = open().use { input ->
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(4096)
            while (true) {
                val count = input.read(chunk)
                if (count < 0) break
                if (buffer.size() + count > COPY_MAX) return RestoreOut.TooBig
                buffer.write(chunk, 0, count)
            }
            buffer.toByteArray()
        }
        val json = StoreJson.parseToJsonElement(bytes.decodeToString()) as? JsonObject ?: return RestoreOut.Bad
        val copy = StoreJson.decodeFromJsonElement(SavedCopy.serializer(), json)
        if (copy.format != COPY_FORMAT || runCatching { java.time.LocalDate.parse(copy.madeOn) }.isFailure) return RestoreOut.Bad
        val record = (json["record"] as? JsonObject)?.let(::decodeWorkspaceRecord) ?: return RestoreOut.Bad
        val register = copy.register
        if ((register == null) != (copy.sha256 == null)) return RestoreOut.Bad
        val key = if (register == null) archive(Workspace(record = record, tourDone = true)) else {
            if (copy.sha256 != registerCopyHash(record, copy.madeOn, register)) return RestoreOut.Bad
            val evidence = checkRegisterCopy(record.id, register)
            val restored = Workspace(record = record.copy(id = newId(), revision = 1),
                tourDone = true, domainRecords = register.records,
                unsynced = register.records.keys)
            importRegisterPictures(evidence) { archive(restored) }
        }
        telemetry.log("copy_open")
        RestoreOut.Ready(key, copy.madeOn, 1)
    }.getOrDefault(RestoreOut.Bad)
}

data class OlderWorkspace(val key: String, val name: String, val date: String, val count: Int)

private fun Core.archive(value: Workspace): String {
    val key = "workspace-${newId()}"
    env.store.putFile("archive/$key.json", StoreJson.encodeToString(Workspace.serializer(), value).toByteArray())
    return key
}

private fun Core.readOlder(key: String): Workspace? {
    if (!archiveKey.matches(key)) return null
    val bytes = env.store.getFile("archive/$key.json") ?: return null
    return runCatching { StoreJson.decodeFromString(Workspace.serializer(), bytes.decodeToString()) }.getOrNull()
}

internal fun Core.archiveCurrent(): Boolean = runCatching {
    val current = workspace.value
    if (current.record != null) archive(current)
}.isSuccess

fun Core.olderWorkspaces(): List<OlderWorkspace> = env.store.archiveWorkspaces().mapNotNull { key ->
    val record = readOlder(key)?.record ?: return@mapNotNull null
    OlderWorkspace(key, record.name, record.updatedAt, 1)
}.sortedByDescending { it.date }

fun Core.openOlderWorkspace(key: String): Boolean {
    val older = readOlder(key) ?: return false
    val record = older.record ?: return false
    val current = workspace.value
    if (!archiveCurrent()) return false
    val time = now()
    val next = when {
        record.id == current.record?.id -> record.copy(
            revision = current.record.revision + if ("workspace" in current.unsynced) 0 else 1,
            updatedAt = time,
        )
        current.ownerUid != null && older.ownerUid != current.ownerUid -> record.copy(
            id = newId(), revision = 1, createdAt = time, updatedAt = time,
        )
        else -> record
    }
    val newOwner = next.id != record.id
    if (!save({ value ->
        if (value != current) null else value.copy(record = next, tourDone = true,
            unsynced = if (newOwner) older.domainRecords.keys else older.unsynced - "workspace",
            domainRecords = older.domainRecords,
            domainBases = if (newOwner) emptyMap() else older.domainBases)
    }, "workspace")) return false
    env.store.deleteFile("archive/$key.json")
    return true
}
