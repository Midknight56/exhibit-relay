package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.registerRecords
import com.midknightltd.exhibitrelay.data.registerUnknowns

@Composable
internal fun UnknownsScreen(core: Core, nav: NavState) {
    val ws by core.workspace.collectAsState()
    val unknowns = remember(ws) { core.registerUnknowns() }
    val records = remember(ws) { ws.registerRecords() }
    ScreenFrame(title = S("unknowns.title"), onBack = { nav.back() }) {
        if (unknowns.isEmpty()) RegisterText(S("unknowns.empty"))
        else {
            SectionTitle(S("unknowns.list"))
            for (record in records.objects) {
                val missing = unknowns[record.id] ?: continue
                CardBox {
                    Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
                        RecordTag(record)
                        missing.forEach { RegisterText(registerProof(it)) }
                        RegisterButton(S("unknowns.open_record")) { nav.to(Screen.ObjectDetail(record.id)) }
                    }
                }
            }
        }
    }
}
