package com.midknightltd.exhibitrelay.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.midknightltd.exhibitrelay.data.CARD_PHOTO_MAX
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.readCardPhoto
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class CardPhoto(val bitmap: Bitmap, val jpeg: ByteArray)

@Composable
internal fun rememberCardCamera(onResult: (CardPhoto?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val result by rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()
    var path by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val file = path?.let(::File)
        path = null
        scope.launch {
            val photo = withContext(Dispatchers.IO) {
                try {
                    if (captured && file != null) decodePhoto(file) else null
                } finally {
                    file?.delete()
                }
            }
            if (captured) result(photo)
        }
    }
    return launchCamera@{
        if (path != null) return@launchCamera
        val file = runCatching {
            val directory = File(context.cacheDir, "export").apply { mkdirs() }
            File.createTempFile("er-camera-", ".jpg", directory)
        }.getOrNull()
        if (file == null) {
            result(null)
            return@launchCamera
        }
        path = file.path
        val launched = runCatching {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.copies", file))
        }
        if (launched.isFailure) {
            file.delete()
            path = null
            result(null)
        }
    }
}

internal suspend fun openCardPhoto(context: Context, uri: Uri): CardPhoto? = withContext(Dispatchers.IO) {
    runCatching {
        val file = File.createTempFile("er-picked-", null, context.cacheDir)
        try {
            val maxInput = 32L * 1024 * 1024
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > maxInput) return@withContext null
                        output.write(buffer, 0, count)
                    }
                }
            } ?: return@withContext null
            decodePhoto(file)
        } finally {
            file.delete()
        }
    }.getOrNull()
}

private fun decodePhoto(file: File): CardPhoto? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null
    val orientation = runCatching {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
        }
    }
    val upright = if (matrix.isIdentity) bitmap else
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    val bytes = ByteArrayOutputStream().use { stream ->
        if (!upright.compress(Bitmap.CompressFormat.JPEG, 85, stream)) return null
        stream.toByteArray()
    }
    if (bytes.size !in 1..CARD_PHOTO_MAX) return null
    CardPhoto(upright, bytes)
}.getOrNull()

@Composable
internal fun StoredCardPicture(core: Core, id: String?) {
    val picture by produceState<Bitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            core.readCardPhoto(id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        }
    }
    val bitmap = picture
    if (bitmap == null) {
        Row(
            modifier = Modifier.fillMaxWidth().testTag("review-empty-picture")
                .dashedEdge(Tokens.p.line, Tokens.corner)
                .padding(horizontal = Tokens.gap, vertical = Tokens.inner),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Tokens.inner),
        ) {
            AppIcon("image", tint = Tokens.p.secondText)
            Text(S("card_review.no_picture"), style = Type.small, modifier = Modifier.weight(1f))
        }
    } else ShowCardPicture(bitmap)
}

@Composable
internal fun ShowCardPicture(bitmap: Bitmap) {
    Image(bitmap.asImageBitmap(), S("card_review.picture"), Modifier.fillMaxWidth().heightIn(max = 320.dp))
}
