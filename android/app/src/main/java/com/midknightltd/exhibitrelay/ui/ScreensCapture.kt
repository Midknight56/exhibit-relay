package com.midknightltd.exhibitrelay.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.midknightltd.exhibitrelay.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun CaptureScreen(core: Core, nav: NavState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gate by core.gate.state.collectAsState()
    var image by remember { mutableStateOf<CardPhoto?>(null) }
    var read by remember { mutableStateOf<CardReading.Read?>(null) }
    var source by remember { mutableStateOf<Job?>(null) }
    var remaining by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var text by rememberSaveable { mutableStateOf("") }
    var typing by rememberSaveable { mutableStateOf(false) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }

    suspend fun readPicture(photo: CardPhoto?) {
        image = photo
        read = null
        text = ""
        typing = true
        issue = null
        if (photo == null) {
            issue = "reason.picture_refused"
            return
        }
        when (val result = core.readCardPicture(photo.bitmap, photo.jpeg.size)) {
            is CardReading.Read -> {
                read = result
                text = result.text
            }
            is CardReading.Type -> issue = result.reason
        }
    }

    fun startRead(load: suspend () -> CardPhoto?) {
        source?.cancel()
        waiting = true
        source = scope.launch {
            try { readPicture(load()) } finally { waiting = false }
        }
    }

    val camera = rememberCardCamera { photo -> startRead { photo } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(16)) { uris ->
        val next = uris.firstOrNull()
        if (next != null) {
            remaining = uris.drop(1)
            startRead { openCardPhoto(context, next) }
        }
    }

    ScreenFrame(title = S("capture.title"), onBack = { nav.back() }) {
        if (!typing && !waiting) RegisterText(S("capture.empty"))
        val modelMissing = gate == com.midknightltd.hybridkit.gate.GateState.Missing
        if (modelMissing) {
            if (issue == null) RegisterText(S("capture.model_missing"))
        } else ReadModelNotice(core, gate)
        RegisterButton(S("capture.camera"), primary = true, enabled = !waiting && remaining.isEmpty(), onClick = camera)
        RegisterButton(S("card_review.picture"), enabled = !waiting && remaining.isEmpty()) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        RegisterButton(S("capture.type"), enabled = !waiting) { typing = true }
        image?.let { ShowCardPicture(it.bitmap) }
        if (waiting) {
            ReadingMark(S("capture.reading"), onStop = { source?.cancel(); waiting = false; typing = true })
        } else if (typing) {
            if (read != null) CaptureReadStatus()
            HintField(label = S("capture.card_text"), value = text, onValueChange = { text = it },
                placeholder = "", modifier = Modifier.fillMaxWidth())
            RegisterButton(if (read == null) S("capture.save") else S("capture.confirm_text"),
                primary = true, enabled = text.isNotBlank()) {
                val photo = image
                val id = photo?.let { core.saveCardPhoto(it.jpeg) }
                val card = if (photo != null && id == null) null else core.saveCard(text, id, reading = read)
                if (card == null) {
                    id?.let(core::removeCardPhoto)
                    issue = "setup.save_failed"
                } else if (remaining.isEmpty()) {
                    nav.to(Screen.Review(card.id))
                } else {
                    val next = remaining.first()
                    remaining = remaining.drop(1)
                    startRead { openCardPhoto(context, next) }
                }
            }
            if (remaining.isNotEmpty()) {
                RegisterButton(S("common.skip")) {
                    val next = remaining.first()
                    remaining = remaining.drop(1)
                    startRead { openCardPhoto(context, next) }
                }
            }
        }
        issue?.takeUnless { it == "capture.model_missing" && !modelMissing }?.let { ErrorLine(registerReason(it)) }
    }
}

/** A card picture was read: the words, and which side read it (a picture is read on the device only). */
@Composable
internal fun CaptureReadStatus() {
    RegisterText(S("capture.read"))
    SourceChip("device")
}
