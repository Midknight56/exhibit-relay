package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
    // One field, one border: the outlined field is itself the tap target, the value and a down arrow inside it.
    val enabled = options.isNotEmpty()
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = Type.smallBold, color = Tokens.p.secondText)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Tokens.touch)
                .clip(RoundedCornerShape(10.dp))
                .background(Tokens.p.surface)
                .border(1.dp, Tokens.p.line, RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = title) { open = true }
                .testTag("picker-field")
                .padding(horizontal = Tokens.gap, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Tokens.inner),
        ) {
            Text(
                text = selected.ifEmpty { title },
                style = Type.body,
                color = if (enabled) Tokens.p.text else Tokens.p.secondText,
                modifier = Modifier.weight(1f),
            )
            AppIcon("keyboard_arrow_down", tint = Tokens.p.secondText)
        }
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
