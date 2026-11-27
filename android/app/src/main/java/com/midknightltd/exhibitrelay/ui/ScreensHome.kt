package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.registerTiles

@Composable
fun HomeScreen(core: Core, nav: NavState) {
    val loadProblem by core.loadProblem.collectAsState()
    val ws by core.workspace.collectAsState()
    val tiles = remember(ws) { core.registerTiles(ws) }
    ScreenFrame(title = S("home.title"), modifier = Modifier.testTag("home-screen")) {
        if (loadProblem != null) {
            ErrorLine(S("err.load"))
            ActionButton(text = S("common.retry"), primary = true, onClick = { core.reload() })
        } else {
            ws.record?.let { SectionTitle(it.name) }
            if (ws.domainRecords.keys.none { it.startsWith("cards/") || it.startsWith("objects/") }) {
                RegisterText(S("home.empty"))
            }
            RegisterButton(S("workspace.add_cards"), primary = true) { nav.to(Screen.Capture) }
            WorkspaceTile(S("workspace.cards_waiting"), tiles.cards_waiting) { nav.to(Screen.Review()) }
            WorkspaceTile(S("workspace.records_in_review"), tiles.records_in_review) { nav.to(Screen.Register(reviewOnly = true)) }
            WorkspaceTile(S("workspace.duplicates_to_check"), tiles.duplicates_to_check) { nav.to(Screen.Duplicates) }
            WorkspaceTile(S("workspace.unknowns"), tiles.unknowns) { nav.to(Screen.Unknowns) }
            RegisterButton(S("register.title")) { nav.to(Screen.Register()) }
            RegisterButton(S("locations.title")) { nav.to(Screen.Places()) }
            RegisterButton(S("history.title")) { nav.to(Screen.History) }
        }
    }
}

@Composable
private fun WorkspaceTile(label: String, count: Int, open: () -> Unit) {
    CardBox(Modifier.fillMaxWidth().heightIn(min = Tokens.touch)
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = open)) {
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
            AdaptiveTableRow(label, S("workspace.tile_count", "count" to count), numeric = true)
        }
    }
}
