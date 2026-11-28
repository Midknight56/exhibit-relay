package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.CardFields
import com.midknightltd.exhibitrelay.logic.CardRecord
import com.midknightltd.exhibitrelay.logic.removeDonorLines
import kotlinx.coroutines.launch

@Composable
internal fun ReviewScreen(core: Core, nav: NavState, id: String?) {
    val ws by core.workspace.collectAsState()
    val records = remember(ws) { ws.registerRecords() }
    val cards = records.cards.filter { it.state != "approved" }
    val card = records.cards.find { it.id == id }
    ScreenFrame(title = S("card_review.title"), onBack = { nav.back() }) {
        when {
            card != null -> key(card.id) { CardEditor(core, nav, card) }
            cards.isEmpty() -> RegisterText(S("card_review.empty"))
            else -> {
                cards.forEach { row ->
                    val label = row.publicCard().transcript.lineSequence().firstOrNull(String::isNotBlank)
                    RegisterButton(label?.take(100) ?: S("card_review.title")) { nav.to(Screen.Review(row.id)) }
                }
            }
        }
    }
}

@Composable
private fun CardEditor(core: Core, nav: NavState, card: CardRecord) {
    val scope = rememberCoroutineScope()
    val gate by core.gate.state.collectAsState()
    var transcript by rememberSaveable { mutableStateOf(card.transcript) }
    var marks by rememberSaveable { mutableStateOf(card.donor_text.orEmpty()) }
    var marking by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var proposal by remember { mutableStateOf<FieldProposal?>(null) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    // Find fields shows its own answer under its button, as web and iPhone do (the screen notice sits at the bottom).
    var fieldsNotice by rememberSaveable { mutableStateOf<String?>(null) }
    val values = remember { mutableStateMapOf(*card.fields.asMap().toList().toTypedArray()) }
    val approved = card.state == "approved"

    fun localSave() = core.editCard(card.id, transcript, marks)

    Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
        SectionTitle(S("card_review.picture"))
        StoredCardPicture(core, card.photo_local_id)
    }
    SectionTitle(S("card_review.transcript"))
    if (editing && !approved) {
        HintField(label = S("card_review.transcript"), value = transcript,
            onValueChange = { transcript = it; proposal = null }, placeholder = "", modifier = Modifier.fillMaxWidth())
        RegisterButton(S("common.done"), enabled = transcript.isNotBlank()) {
            if (localSave()) editing = false else notice = "setup.save_failed"
        }
    } else {
        IndexCard(transcript, marks.lines().filter(String::isNotBlank).toSet(), values.values.map { it.quote })
        if (!approved) RegisterButton(S("card_review.edit"), enabled = !loading) { editing = true }
    }
    if (!approved) {
        RegisterButton(S("card_review.mark_donor_line"), enabled = !loading) { marking = !marking }
        if (marking) transcript.lines().filter(String::isNotBlank).distinct().forEach { line ->
            val selected = line in marks.lines()
            PalSwitch(title = line, on = selected, onToggle = {
                val old = marks.lines().filter(String::isNotBlank)
                marks = (if (selected) old - line else (old + line).distinct()).joinToString("\n")
                proposal = null
                if (!localSave()) notice = "setup.save_failed"
            })
        }
        RegisterButton(S("up.feature_f2_fields"), enabled = !loading && transcript.isNotBlank()) {
            if (!localSave()) {
                notice = "setup.save_failed"
            } else {
                loading = true
                notice = null
                fieldsNotice = null
                scope.launch {
                    try {
                        val answer = core.proposeCardFields(card.id)
                        if (answer == null) fieldsNotice = if (core.gate.isReady) "reason.fields_refused" else "gate.missing" else {
                            proposal = answer
                            values.putAll(answer.fields.asMap())
                        }
                    } finally { loading = false }
                }
            }
        }
        if (fieldsNotice == "gate.missing" && gate != com.midknightltd.hybridkit.gate.GateState.Missing) {
            ReadModelNotice(core, gate)
        } else fieldsNotice?.let { ErrorLine(registerReason(if (it == "gate.missing") "reason.fields_refused" else it)) }
        // Which side answered, under its button, as on the web.
        proposal?.let { SourceChip(it.side) }
    }

    SerifHeading(S("card_review.fields"))
    if (loading) ReadingMark()
    else if (approved) RegisterText(S("card_review.approved"))
    else proposal?.let { RegisterText(S("card_review.proposal")) }

    val clean = removeDonorLines(transcript, marks)
    for (name in registerFieldKeys) {
        val value = values.getValue(name)
        CardBox {
            Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
                if (approved) {
                    AdaptiveTableRow(registerFieldTitle(name), value.value)
                    if (value.quote.isNotBlank()) AdaptiveTableRow(S("card_review.source_words"), value.quote)
                } else {
                    HintField(label = registerFieldTitle(name), value = value.value, placeholder = "", onValueChange = {
                        values[name] = value.copy(value = it, quote = if (value.quote.isBlank() || value.quote == value.value) it else value.quote)
                    })
                    if (proposal != null && value.value.isBlank()) {
                        Text(
                            S(if (name == "date_received") "card_review.no_date" else "card_review.no_value"),
                            style = Type.small,
                            color = Tokens.p.secondText,
                        )
                    }
                    HintField(label = S("card_review.source_words"), value = value.quote, placeholder = "", onValueChange = {
                        values[name] = value.copy(quote = it, value = if (value.value.isBlank() || value.value == value.quote) it else value.value)
                    })
                }
            }
        }
    }
    notice?.let { ErrorLine(registerReason(it)) }
    if (!approved) {
        val fields = CardFields(values.getValue("number"), values.getValue("object_name"),
            values.getValue("date_received"), values.getValue("description"), values.getValue("location_note"))
        val issue = cardApprovalIssue(fields)
        if (issue != null && transcript.isNotBlank()) RegisterText(registerReason(issue))
        RegisterButton(S("card_review.approve_card"), primary = true, enabled = !loading && transcript.isNotBlank() && issue == null) {
            if (fields.checkedAgainst(clean) != fields) {
                notice = "reason.value_refused"
            } else if (!localSave()) {
                notice = "setup.save_failed"
            } else {
                val model = proposal?.takeIf { it.fields == fields }
                val saved = core.confirmCard(card.id, fields, model?.side, model?.model)
                if (saved == null) notice = "setup.save_failed"
                else nav.to(Screen.ObjectDetail(saved.linkedObject.id, card.id))
            }
        }
    }
}
