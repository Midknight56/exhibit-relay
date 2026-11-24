package com.midknightltd.exhibitrelay.data

import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

internal const val REGISTER_COPY_MAX = 96 * 1024 * 1024

@Serializable
internal data class RegisterCopy(
    val records: Map<String, JsonObject>,
    val pictures: Map<String, String>,
)

private fun pictureIds(rows: Map<String, JsonObject>): Set<String> = rows.asSequence()
    .filter { it.key.startsWith("cards/") }
    .mapNotNull { (_, row) -> (row["photo_local_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content }
    .toSortedSet()

internal fun Core.buildRegisterCopy(snapshot: Workspace): RegisterCopy? {
    val rows = snapshot.domainRecords.toSortedMap()
    if (rows.isEmpty()) return null
    var pictureBytes = 0L
    val encoder = Base64.getEncoder()
    val pictures = pictureIds(rows).associateWith { id ->
        val bytes = checkNotNull(readCardPhoto(id))
        pictureBytes += bytes.size
        require(bytes.size in 1..CARD_PHOTO_MAX && pictureBytes <= REGISTER_COPY_MAX * 3L / 4)
        encoder.encodeToString(bytes)
    }
    return RegisterCopy(rows, pictures)
}

internal fun registerCopyHash(record: WorkspaceRecord, madeOn: String, payload: RegisterCopy): String {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(madeOn.toByteArray())
    digest.update(0)
    digest.update(StoreJson.encodeToString(WorkspaceRecord.serializer(), record).toByteArray())
    digest.update(0)
    return digest.digest(StoreJson.encodeToString(RegisterCopy.serializer(), payload).toByteArray())
        .joinToString("") { "%02x".format(it) }
}

internal fun Core.checkRegisterCopy(workspaceId: String, copy: RegisterCopy): Map<String, ByteArray> {
    val domain = DomainSync.config()
    for ((key, row) in copy.records) {
        val target = requireNotNull(domain.target("users/device/workspaces/$workspaceId/$key"))
        val schema = requireNotNull(target.collection).schema
        require(target.id == row["id"]?.jsonPrimitive?.content && guard.check(schema, row).ok)
        require(domain.allows(target, domain.body(target, row)))
    }
    require(pictureIds(copy.records) == copy.pictures.keys)
    val records = Workspace(domainRecords = copy.records).registerRecords()
    val cards = records.cards.mapTo(mutableSetOf()) { it.id }
    val places = records.places.mapTo(mutableSetOf()) { it.id }
    require(records.objects.all { row -> row.card_ids.all { it in cards } && (row.place_id == null || row.place_id in places) })
    // PlaceMove also checks references. Validate with the existing rule at the stored revision.
    for (place in records.places) require(movePlaceForCopy(records, place))

    val decoder = Base64.getDecoder()
    return copy.pictures.mapValues { (id, encoded) ->
        require(photoPath(id) != null && encoded.length <= ((CARD_PHOTO_MAX + 2) / 3) * 4)
        decoder.decode(encoded).also { require(it.size in 1..CARD_PHOTO_MAX) }
    }
}

private fun movePlaceForCopy(records: com.midknightltd.exhibitrelay.logic.WorkspaceRecords,
    place: com.midknightltd.exhibitrelay.logic.PlaceRecord): Boolean =
    com.midknightltd.exhibitrelay.logic.movePlace(
        records.places.map { if (it.id == place.id) it.copy(revision = 1) else it },
        place.id, place.parent_id, place.updated_at,
    ).ok

internal fun Core.importRegisterPictures(pictures: Map<String, ByteArray>, archive: () -> String): String {
    val inserts = pictures.filter { (id, bytes) ->
        val prior = readCardPhoto(id)
        require(prior == null || prior.contentEquals(bytes))
        prior == null
    }
    val written = mutableListOf<String>()
    try {
        for ((id, bytes) in inserts) {
            env.store.putFile(checkNotNull(photoPath(id)), bytes)
            written += id
        }
        return archive()
    } catch (error: Exception) {
        written.forEach(::removeCardPhoto)
        throw error
    }
}
