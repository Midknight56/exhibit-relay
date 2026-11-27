package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.Format
import com.midknightltd.exhibitrelay.data.registerRecords

@Composable
internal fun HistoryScreen(core: Core, nav: NavState) {
    val ws by core.workspace.collectAsState()
    val records = remember(ws) { ws.registerRecords() }
    var filter by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(core) { core.telemetry.log("history_open") }
    val targets = (records.objects.associate { it.id to it.number } + records.places.associate { it.id to it.label } +
        records.cards.associate { it.id to it.fields.number.value.ifBlank { it.id } })
    val rows = records.history.asReversed().filter {
        filter.isBlank() || it.target.contains(filter, ignoreCase = true) ||
            targets[it.target].orEmpty().contains(filter, ignoreCase = true)
    }
    ScreenFrame(title = S("history.title"), onBack = { nav.back() }) {
        HintField(label = S("history.filter_by_record"), value = filter, onValueChange = { filter = it }, placeholder = "")
        if (rows.isEmpty()) RegisterText(if (filter.isBlank()) S("history.empty") else S("history.no_matches"))
        else {
            SectionTitle(S("history.list"))
            for (row in rows) CardBox {
                Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
                    AdaptiveTableRow(S("history.record"), targets[row.target] ?: row.target)
                    AdaptiveTableRow(S("history.action"), historyAction(row.action))
                    if (row.old.isNotBlank()) AdaptiveTableRow(S("history.before"), historyValue(row.old, targets))
                    if (row.new.isNotBlank()) AdaptiveTableRow(S("history.after"), historyValue(row.new, targets))
                    AdaptiveTableRow(S("history.when"), Format.dateTime(row.at))
                }
            }
        }
    }
}

private fun historyAction(action: String): String = when (action) {
    "field_approve" -> S("card_review.approve_card")
    "object_approve", "approve_description" -> S("object.approve")
    "link_card" -> S("object.link_card")
    "renumber" -> S("duplicates.renumber")
    "name" -> S("field.object_name")
    "description" -> S("field.description")
    "keep" -> S("duplicates.keep")
    "merge" -> S("duplicates.merge")
    "place_add" -> S("locations.add_place")
    "move" -> S("locations.move")
    "csv_import" -> S("import.run")
    else -> S("history.action")
}

private fun historyValue(value: String, targets: Map<String, String>): String = when (value) {
    "new", "read" -> S("card_review.proposal")
    "draft", "reviewed", "approved" -> registerStatus(value)
    else -> targets[value] ?: value
}
