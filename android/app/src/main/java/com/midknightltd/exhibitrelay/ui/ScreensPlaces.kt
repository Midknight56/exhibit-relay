package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.logic.PlaceRecord
import kotlinx.coroutines.launch

@Composable
internal fun PlacesScreen(core: Core, nav: NavState, objectId: String?) {
    val ws by core.workspace.collectAsState()
    val records = remember(ws) { ws.registerRecords() }
    val scope = rememberCoroutineScope()
    val gate by core.gate.state.collectAsState()
    var label by rememberSaveable { mutableStateOf("") }
    var parent by rememberSaveable { mutableStateOf<String?>(null) }
    var moveObject by rememberSaveable(objectId) { mutableStateOf(objectId) }
    var selectedPlace by rememberSaveable { mutableStateOf<String?>(null) }
    var movePlace by rememberSaveable { mutableStateOf<String?>(null) }
    var newParent by rememberSaveable { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val places = remember(records.places) { placeOrder(records.places) }
    val options = listOf(null to S("object.no_location")) + places.map { (place, _) -> place.id to place.label }
    val camera = rememberCardCamera { photo ->
        if (photo != null) {
            reading = true
            scope.launch {
                try {
                    when (val result = core.readCardPicture(photo.bitmap, photo.jpeg.size)) {
                        is CardReading.Read -> {
                            issue = null
                            label = result.text.trim()
                        }
                        is CardReading.Type -> issue = when (result.reason) {
                            "capture.model_missing" -> "locations.shelf_label_model_missing"
                            "reason.picture_refused" -> "locations.shelf_label_unreadable"
                            else -> result.reason
                        }
                    }
                } finally { reading = false }
            }
        } else issue = "locations.shelf_label_unreadable"
    }
    ScreenFrame(title = S("locations.title"), onBack = { nav.back() }) {
        if (places.isEmpty()) RegisterText(S("locations.empty"))
        else {
            SectionTitle(S("locations.tree"))
            for ((place, depth) in places) {
                Column(
                    Modifier.padding(start = Tokens.inner * depth.coerceAtMost(5)),
                    verticalArrangement = Arrangement.spacedBy(Tokens.inner),
                ) {
                    RegisterButton(place.label) {
                        movePlace = if (movePlace == place.id) null else place.id
                        newParent = place.parent_id
                    }
                    if (movePlace == place.id) {
                        RegisterPicker(S("locations.parent_place"), newParent, options.filterNot { it.first == place.id }) { newParent = it }
                        RegisterButton(S("locations.move")) {
                            issue = core.moveRegisterPlace(place.id, newParent)
                            if (issue == null) movePlace = null
                        }
                    }
                }
            }
        }
        RegisterButton(S("locations.add_place"), primary = true) { adding = !adding }
        if (adding) {
            HintField(label = S("locations.place_name"), value = label, placeholder = "", onValueChange = { label = it })
            RegisterPicker(S("locations.parent_place"), parent, options) { parent = it }
            RegisterButton(S("locations.shelf_label_picture"), enabled = !reading, onClick = camera)
            if (issue == "locations.shelf_label_model_missing" && gate != com.midknightltd.hybridkit.gate.GateState.Missing) {
                ReadModelNotice(core, gate)
            }
            if (reading) ReadingMark(S("capture.reading"))
            RegisterButton(S("common.save"), primary = true, enabled = label.isNotBlank() && !reading) {
                if (core.addPlace(label, parent) == null) {
                    issue = "reason.invalid_label"
                } else {
                    issue = null
                    label = ""
                    parent = null
                    adding = false
                }
            }
        }
        if (records.objects.isNotEmpty()) {
            val list = records.objects.map { it.id to it.name }
            RegisterPicker(S("object.title"), moveObject, list) {
                moveObject = it
                selectedPlace = records.objects.find { row -> row.id == it }?.place_id
            }
            val record = records.objects.find { it.id == moveObject }
            if (record != null) {
                LaunchedEffect(record.id) { selectedPlace = record.place_id }
                RegisterPicker(S("locations.move_to"), selectedPlace, options) { selectedPlace = it }
                RegisterButton(S("locations.move"), primary = true, enabled = selectedPlace != record.place_id) {
                    issue = core.moveRegisterObject(record.id, selectedPlace)
                }
            }
        }
        issue?.takeUnless {
            it == "locations.shelf_label_model_missing" && gate != com.midknightltd.hybridkit.gate.GateState.Missing
        }?.let { ErrorLine(registerReason(it)) }
    }
}

private fun placeOrder(places: List<PlaceRecord>): List<Pair<PlaceRecord, Int>> {
    val children = places.groupBy { it.parent_id }
    val seen = mutableSetOf<String>()
    return buildList {
        fun visit(root: PlaceRecord, depth: Int) {
            if (!seen.add(root.id)) return
            add(root to depth)
            children[root.id].orEmpty().sortedBy { it.label }.forEach { visit(it, depth + 1) }
        }
        children[null].orEmpty().sortedBy { it.label }.forEach { visit(it, 0) }
        places.filterNot { it.id in seen }.forEach { visit(it, 0) }
    }
}
