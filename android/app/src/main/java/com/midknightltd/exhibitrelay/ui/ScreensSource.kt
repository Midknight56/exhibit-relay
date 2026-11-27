package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.registerRecords

@Composable
internal fun SourceScreen(core: Core, nav: NavState, id: String) {
    val ws by core.workspace.collectAsState()
    val records = remember(ws) { ws.registerRecords() }
    val record = records.objects.find { it.id == id }
    ScreenFrame(title = S("source.title"), onBack = { nav.back() }) {
        if (record == null) {
            RegisterText(S("source.empty"))
            return@ScreenFrame
        }
        val links = records.cards.filter { it.id in record.card_ids && it.state == "approved" }
        val current = mapOf("number" to record.number, "object_name" to record.name, "description" to record.description)
        for (field in registerFieldKeys) {
            val sources = links.mapNotNull { card ->
                val value = card.fields.asMap()[field] ?: return@mapNotNull null
                if (value.value.isBlank() || value.quote.isBlank() || (field in current && current[field] != value.value)) null else card to value
            }
            CardBox {
                Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
                    SectionTitle(registerFieldTitle(field))
                    if (sources.isEmpty()) {
                        val value = current[field] ?: links.firstNotNullOfOrNull {
                            it.fields.asMap()[field]?.value?.takeIf(String::isNotBlank)
                        }
                        if (value.isNullOrBlank()) RegisterText(S("source.no_value"))
                        else {
                            RegisterText(value)
                            RegisterText(S("source.saved_value"))
                        }
                    } else for ((card, value) in sources) {
                        RegisterText(value.value)
                        AdaptiveTableRow(S("card_review.source_words"), value.quote)
                        RegisterButton(S("source.open_card")) { nav.to(Screen.Review(card.id)) }
                    }
                }
            }
        }
    }
}
