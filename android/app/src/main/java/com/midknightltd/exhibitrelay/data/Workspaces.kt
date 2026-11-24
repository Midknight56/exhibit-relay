package com.midknightltd.exhibitrelay.data

import java.io.InputStream
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

private const val COPY_MAX = REGISTER_COPY_MAX
private val archiveKey = Regex("workspace-[a-f0-9-]{36}")

/** Writes the saved copy to [out] a picture at a time (shared/fixtures/copy/golden_copy.json is the format). */
fun Core.buildCopy(out: java.io.OutputStream) {
    writeCopy(out, now())
    telemetry.log("copy_save")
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
    return try {
        val (key, madeOn) = openCopy(open) { archive(it) }
        telemetry.log("copy_open")
        RestoreOut.Ready(key, madeOn, 1)
    } catch (_: CopyTooBig) {
        RestoreOut.TooBig
    } catch (_: Exception) {
        RestoreOut.Bad
    } catch (_: OutOfMemoryError) {
        RestoreOut.Bad
    }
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
