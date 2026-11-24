package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.logic.ObjectRecord
import kotlinx.coroutines.launch

@Composable
internal fun ObjectScreen(core: Core, nav: NavState, id: String?, cardId: String?) {
    val ws by core.workspace.collectAsState()
    val records = remember(ws) { ws.registerRecords() }
    val record = records.objects.find { it.id == id }
    val card = records.cards.find { it.id == cardId && it.state == "approved" }
    val scope = rememberCoroutineScope()
    var number by rememberSaveable(id, cardId) { mutableStateOf(record?.number ?: card?.fields?.number?.value.orEmpty()) }
    var name by rememberSaveable(id, cardId) { mutableStateOf(record?.name ?: card?.fields?.object_name?.value.orEmpty()) }
    var description by rememberSaveable(id, cardId) {
        mutableStateOf(record?.description ?: card?.fields?.description?.value.orEmpty())
    }
    var cardIds by rememberSaveable(id, cardId) { mutableStateOf(ArrayList(record?.card_ids ?: listOfNotNull(card?.id))) }
    var linking by rememberSaveable { mutableStateOf(false) }
    var drafting by remember { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf(false) }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    ScreenFrame(title = S("object.title"), onBack = { nav.back() }) {
        if (id != null && record == null) {
            RegisterText(S("object.empty"))
            return@ScreenFrame
        }
        if (record != null) RecordTag(record)
        HintField(label = S("field.number"), value = number, placeholder = records.settings.firstOrNull()?.pattern.orEmpty(),
            onValueChange = { number = it })
        HintField(label = S("field.object_name"), value = name, placeholder = "", onValueChange = { name = it })
        HintField(label = S("field.description"), value = description, placeholder = "", onValueChange = { description = it; draft = false })
        if (draft) ChipView(S("object.draft"), kind = ChipKind.Waiting)
        if (drafting) ReadingMark()
        if (record != null) {
            RegisterButton(S("object.draft_description"), enabled = !drafting) {
                drafting = true
                issue = null
                scope.launch {
                    try {
                        val result = core.draftRegisterDescription(record.id)
                        if (result.text != null) {
                            description = result.text
                            draft = true
                        } else issue = result.reason
                    } finally { drafting = false }
                }
            }
        }
        if (record != null) {
            AdaptiveTableRow(S("object.location"),
                records.places.find { it.id == record.place_id }?.label ?: S("object.no_location"))
            RegisterButton(S("locations.move")) { nav.to(Screen.Places(record.id)) }
            RegisterButton(S("object.view_source")) { nav.to(Screen.Source(record.id)) }
        }
        SectionTitle(S("object.links"))
        if (cardIds.isEmpty()) RegisterText(S("object.no_links"))
        records.cards.filter { it.id in cardIds }.forEach { linked ->
            val label = linked.fields.object_name.value.ifBlank { linked.fields.number.value }.ifBlank { S("card_review.title") }
            RegisterButton(label) { nav.to(Screen.Review(linked.id)) }
        }
        RegisterButton(S("object.link_card")) { linking = !linking }
        if (linking) records.cards.filter { it.state == "approved" }.forEach { candidate ->
            val label = candidate.fields.object_name.value.ifBlank { candidate.fields.number.value }.ifBlank { S("card_review.title") }
            PalSwitch(label, candidate.id in cardIds, onToggle = {
                cardIds = ArrayList(if (candidate.id in cardIds) cardIds - candidate.id else cardIds + candidate.id)
            })
        }
        issue?.let { ErrorLine(registerReason(it)) }
        if (issue == "duplicates.title") RegisterButton(S("duplicates.title")) { nav.to(Screen.Duplicates) }
        RegisterButton(S("object.approve"), primary = true, enabled = !drafting) {
            val result = core.saveApprovedObject(id, number, name, description, cardIds)
            if (result.record == null) {
                issue = if (result.reason == "duplicate_in_file") "duplicates.title" else result.reason ?: "setup.save_failed"
            } else {
                issue = null
                draft = false
                if (id == null) nav.to(Screen.ObjectDetail(result.record.id))
            }
        }
    }
}

@Composable
internal fun RecordTag(record: ObjectRecord, nav: NavState? = null, duplicate: Boolean = false) {
    CardBox(raised = duplicate) {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
            val kind = if (duplicate) ChipKind.Error else if (record.status == "approved") ChipKind.Device else ChipKind.Plain
            val cord = if (duplicate) Tokens.p.accent else Tokens.p.line
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(width = Tokens.edge, height = Tokens.chipHeight)) {
                    val tip = Offset(size.width * .75f, center.y)
                    drawLine(cord, Offset(0f, center.y + size.height * .2f), tip, Tokens.hairline.toPx())
                    drawCircle(cord, radius = size.width * .2f, center = tip, style = Stroke(Tokens.hairline.toPx()))
                }
                ChipView(S("object.number_tag", "number" to record.number), kind = kind)
            }
            RegisterText(record.name, emphasis = true)
            AdaptiveTableRow(S("object.status"), registerStatus(record.status))
            if (nav != null) RegisterButton(S("unknowns.open_record")) { nav.to(Screen.ObjectDetail(record.id)) }
        }
    }
}
