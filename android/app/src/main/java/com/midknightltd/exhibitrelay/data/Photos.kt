package com.midknightltd.exhibitrelay.data

internal const val CARD_PHOTO_MAX = 4 * 1024 * 1024
private val photoIdPattern = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")

internal fun photoPath(id: String): String? =
    if (photoIdPattern.matches(id)) "work/card-pictures/$id" else null

internal fun Core.saveCardPhoto(bytes: ByteArray): String? {
    if (bytes.size !in 1..CARD_PHOTO_MAX) return null
    val id = newId()
    return runCatching {
        env.store.putFile(checkNotNull(photoPath(id)), bytes)
        id
    }.getOrNull()
}

internal fun Core.readCardPhoto(id: String?): ByteArray? =
    id?.let(::photoPath)?.let(env.store::getFile)

internal fun Core.removeCardPhoto(id: String) {
    photoPath(id)?.let(env.store::deleteFile)
}
