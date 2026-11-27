package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val gate by core.gate.state.collectAsState()
    var number by rememberSaveable(id, cardId) { mutableStateOf(record?.number ?: card?.fields?.number?.value.orEmpty()) }
    var name by rememberSaveable(id, cardId) { mutableStateOf(record?.name ?: card?.fields?.object_name?.value.orEmpty()) }
    var description by rememberSaveable(id, cardId) {
        mutableStateOf(record?.description ?: card?.fields?.description?.value.orEmpty())
    }
    var cardIds by rememberSaveable(id, cardId) { mutableStateOf(ArrayList(record?.card_ids ?: listOfNotNull(card?.id))) }
    var linking by rememberSaveable { mutableStateOf(false) }
    var drafting by remember { mutableStateOf(false) }
    var savedDraft by rememberSaveable(id) { mutableStateOf<String?>(null) }
    val draft = remember(savedDraft) { savedDraft?.let { StoreJson.decodeFromString(DescriptionDraft.serializer(), it) } }
    var issue by rememberSaveable { mutableStateOf<String?>(null) }
    ScreenFrame(title = S("object.title"), onBack = { nav.back() }) {
        if (id != null && record == null) {
            RegisterText(S("object.empty"))
            return@ScreenFrame
        }
        if (record != null) {
            ObjectSummary(
                record = record,
                place = records.places.find { it.id == record.place_id }?.label ?: S("object.no_location"),
                onViewSources = { nav.to(Screen.Source(record.id)) },
                onMove = { nav.to(Screen.Places(record.id)) },
            )
        }
        HintField(label = S("field.number"), value = number, placeholder = records.settings.firstOrNull()?.pattern.orEmpty(),
            onValueChange = { number = it })
        HintField(label = S("field.object_name"), value = name, placeholder = "", onValueChange = { name = it })
        if (record != null) {
            RegisterButton(S("object.draft_description"), enabled = !drafting) {
                drafting = true
                issue = null
                scope.launch {
                    try {
                        val result = core.draftRegisterDescription(record.id)
                        if (result.text != null) {
                            description = result.text
                            savedDraft = StoreJson.encodeToString(DescriptionDraft.serializer(), result)
                        } else issue = result.reason
                    } finally { drafting = false }
                }
            }
        }
        val showModelNotice = issue == "gate.missing" && gate != com.midknightltd.hybridkit.gate.GateState.Missing
        if (showModelNotice) ReadModelNotice(core, gate)
        if (drafting) ReadingMark(S("writing"))
        val showDraftCard = record != null && draft != null
        Column(
            modifier = if (showDraftCard) {
                Modifier.fillMaxWidth().testTag("object-draft-card")
                    .dashedEdge(Tokens.p.line, Tokens.corner).padding(Tokens.gap)
            } else Modifier,
            verticalArrangement = Arrangement.spacedBy(Tokens.inner),
        ) {
            if (showDraftCard) {
                ChipView(S("object.draft"), kind = ChipKind.Waiting)
                // Which side wrote it, as on the web.
                draft.side?.let { SourceChip(it) }
            }
            HintField(label = S("field.description"), value = description, placeholder = "",
                onValueChange = { description = it; savedDraft = null })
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
        issue?.takeUnless { showModelNotice }?.let { ErrorLine(registerReason(if (it == "gate.missing") "invalid_answer" else it)) }
        if (issue == "duplicates.title") RegisterButton(S("duplicates.title")) { nav.to(Screen.Duplicates) }
        val action = if (draft != null || record?.status != "approved") "object.approve" else "common.save"
        RegisterButton(S(action), primary = true, enabled = !drafting) {
            val result = if (draft != null && id != null) core.approveRegisterDescription(id, draft)
            else core.saveApprovedObject(id, number, name, description, cardIds)
            if (result.record == null) {
                issue = if (result.reason == "duplicate_in_file") "duplicates.title" else result.reason ?: "setup.save_failed"
            } else {
                issue = null
                savedDraft = null
                description = result.record.description
                if (id == null) nav.to(Screen.ObjectDetail(result.record.id))
            }
        }
    }
}

@Composable
private fun ObjectSummary(record: ObjectRecord, place: String, onViewSources: () -> Unit, onMove: () -> Unit) {
    CardBox(Modifier.testTag("object-summary")) {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
            NumberTag(record.number)
            val headingStyle = Type.title.let { if (largeText()) it else it.copy(fontSize = 30.sp, lineHeight = 34.sp) }
            Text(record.name, Modifier.semantics { heading() }, style = headingStyle)
            Column(Modifier.fillMaxWidth().testTag("object-heading-rule"), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                repeat(2) { Spacer(Modifier.fillMaxWidth().height(1.dp).background(Tokens.p.line)) }
            }
            ObjectSummaryRow(S("object.status")) {
                LedgerStatus(registerStatus(record.status), record.status == "approved", Modifier.testTag("object-summary-status"))
            }
            Spacer(Modifier.fillMaxWidth().height(Tokens.hairline).background(Tokens.p.hair).testTag("object-status-rule"))
            ObjectSummaryRow(S("object.location")) { RegisterText(place) }
            ButtonRow {
                RegisterButton(S("object.view_source"), onClick = onViewSources)
                RegisterButton(S("locations.move"), onClick = onMove)
            }
        }
    }
}

@Composable
private fun ObjectSummaryRow(label: String, value: @Composable () -> Unit) {
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Text(label, style = Type.smallBold)
            value()
        },
    ) { (labelText, rowValue), constraints ->
        val width = constraints.maxWidth
        val gap = Tokens.gap.roundToPx()
        val labelBox = labelText.measure(constraints.copy(minWidth = 0))
        val remaining = width - labelBox.width - gap
        // Keep the value on the same line only if it fits whole.
        val sideBySide = rowValue.maxIntrinsicWidth(Constraints.Infinity) <= remaining
        val valueBox = rowValue.measure(constraints.copy(minWidth = 0, maxWidth = if (sideBySide) remaining else width))
        val height = if (sideBySide) maxOf(labelBox.height, valueBox.height) else labelBox.height + gap + valueBox.height
        layout(width, height) {
            if (sideBySide) {
                labelBox.placeRelative(0, (height - labelBox.height) / 2)
                valueBox.placeRelative(width - valueBox.width, (height - valueBox.height) / 2)
            } else {
                labelBox.placeRelative(0, 0)
                valueBox.placeRelative(0, labelBox.height + gap)
            }
        }
    }
}

@Composable
internal fun RecordTag(record: ObjectRecord, nav: NavState? = null, duplicate: Boolean = false) {
    CardBox(raised = duplicate) {
        Column(Modifier.testTag("tag-card-content"), verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
            TaggedName(record.number, record.name, duplicate)
            AdaptiveTableRow(S("object.status"), registerStatus(record.status))
            if (nav != null) RegisterButton(S("unknowns.open_record")) { nav.to(Screen.ObjectDetail(record.id)) }
        }
    }
}
