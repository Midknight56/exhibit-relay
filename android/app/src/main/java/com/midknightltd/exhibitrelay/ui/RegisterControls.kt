package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun RegisterText(text: String, emphasis: Boolean = false) {
    Text(text, color = Tokens.p.text, style = if (emphasis) Type.bodyBold else Type.body)
}

@Composable
internal fun RegisterButton(title: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    ActionButton(text = title, primary = primary, modifier = Modifier.fillMaxWidth(), enabled = enabled, onClick = onClick)
}

@Composable
internal fun <T> RegisterPicker(
    title: String,
    current: T,
    options: List<Pair<T, String>>,
    onChange: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == current }?.second.orEmpty()
    FieldBox(label = title) {
        RegisterButton(selected.ifEmpty { title }, enabled = options.isNotEmpty()) { open = true }
    }
    if (open) {
        ThemedDialog(
            onDismissRequest = { open = false },
            title = { RegisterText(title, emphasis = true) },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(Tokens.inner),
                ) {
                    items(options) { (id, label) ->
                        RegisterButton(label, primary = id == current) {
                            onChange(id)
                            open = false
                        }
                    }
                }
            },
            confirmButton = { QuietButton(S("common.cancel"), onClick = { open = false }) },
        )
    }
}
