package com.midknightltd.exhibitrelay.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.midknightltd.exhibitrelay.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CaptureScreen(core: Core, nav: NavState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gate by core.gate.state.collectAsState()
    var image by remember { mutableStateOf<CardPhoto?>(null) }
    var read by remember { mutableStateOf<CardReading.Read?>(null) }
    var source by remember { mutableStateOf<Job?>(null) }
    var remaining by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val text = rememberTextFieldState()
    var photoText by rememberSaveable { mutableStateOf<String?>(null) }
    val photoDigits = remember(photoText) { cardPhotoDigitWords(photoText) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }

    LaunchedEffect(text) {
        snapshotFlow { text.text.isBlank() }.collect { blank ->
            if (blank) photoText = cardPhotoAfter(photoText, CardTextChange.Edit, text.text.toString())
        }
    }

    suspend fun readPicture(photo: CardPhoto?) {
        image = photo
        read = null
        text.setTextAndPlaceCursorAtEnd("")
        photoText = cardPhotoAfter(photoText, CardTextChange.Photo)
        typing = true
        issue = null
        if (photo == null) {
            issue = "reason.picture_refused"
            return
        }
        when (val result = core.readCardPicture(photo.bitmap, photo.jpeg.size)) {
            is CardReading.Read -> {
                read = result
                text.setTextAndPlaceCursorAtEnd(result.text)
                photoText = cardPhotoAfter(photoText, CardTextChange.Photo, result.text)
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
            val label = S("capture.card_text")
            FieldBox(label = label, boxModifier = Modifier.testTag("hint-field-border")) {
                BasicTextField(
                    state = text,
                    textStyle = Type.body,
                    cursorBrush = SolidColor(Tokens.p.focus),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Tokens.touch)
                        .semantics { contentDescription = label }
                        .contentReceiver { content ->
                            if (content.source == TransferableContent.Source.Clipboard) {
                                val clip = content.clipEntry.clipData
                                if ((0 until clip.itemCount).any { !clip.getItemAt(it).text.isNullOrEmpty() }) {
                                    photoText = cardPhotoAfter(photoText, CardTextChange.Paste)
                                }
                            }
                            content
                        }
                        .padding(horizontal = Tokens.inner, vertical = 12.dp),
                )
            }
            if (photoDigits != null && text.text.isNotBlank()) {
                Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(S("capture.photo_check"), style = Type.smallBold, color = Tokens.p.text)
                    Text(S("capture.photo_check_detail"), style = Type.small, color = Tokens.p.secondText)
                    if (photoDigits.isNotEmpty()) {
                        Text(S("capture.photo_check_digits", "words" to photoDigits.joinToString()),
                            style = Type.small, color = Tokens.p.secondText)
                    }
                }
            }
            RegisterButton(if (read == null) S("capture.save") else S("capture.confirm_text"),
                primary = true, enabled = text.text.isNotBlank()) {
                val photo = image
                val id = photo?.let { core.saveCardPhoto(it.jpeg) }
                val card = if (photo != null && id == null) null else core.saveCard(text.text.toString(), id, reading = read)
                if (card == null) {
                    id?.let(core::removeCardPhoto)
                    issue = "setup.save_failed"
                } else {
                    photoText = cardPhotoAfter(photoText, CardTextChange.Save)
                    if (remaining.isEmpty()) {
                        nav.to(Screen.Review(card.id))
                    } else {
                        val next = remaining.first()
                        remaining = remaining.drop(1)
                        startRead { openCardPhoto(context, next) }
                    }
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
