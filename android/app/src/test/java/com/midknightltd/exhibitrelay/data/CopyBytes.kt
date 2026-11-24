package com.midknightltd.exhibitrelay.data

/** The saved copy as bytes, for tests (the app streams it to a file). */
internal fun Core.copyBytes(): ByteArray = java.io.ByteArrayOutputStream().also { copyArchive(it) }.toByteArray()
