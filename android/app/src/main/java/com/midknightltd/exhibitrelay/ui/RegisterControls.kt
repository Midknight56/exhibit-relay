package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.sp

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

/**
 * One file action as the kit's list row (inside ListCard), with a real off state while a save runs: the raised fill
 * and a dashed edge, never a fade alone. A row that opens another screen ends in a chevron.
 */
@Composable
internal fun FileRow(name: String, enabled: Boolean = true, next: Boolean = false, divider: Boolean = false, onClick: () -> Unit) {
    val p = Tokens.p
    // 6 dp above and below the tap area inside the card: two rows' tap areas are 12 dp apart, the hairline between.
    Column(Modifier.fillMaxWidth()) {
        if (divider) Spacer(Modifier.padding(start = Tokens.edge).fillMaxWidth().height(Tokens.hairline).background(p.hair))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .heightIn(min = 52.dp)
                .then(if (enabled) Modifier else Modifier.background(p.raised).drawBehind {
                    val inset = 6.dp.toPx()
                    drawRoundRect(
                        color = p.line, topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset),
                        cornerRadius = CornerRadius(6.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                    )
                })
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = Tokens.edge, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Tokens.gap),
        ) {
            Text(name, style = Type.bodyBold.copy(fontSize = 18.sp), color = if (enabled) p.text else p.secondOnRaised, modifier = Modifier.weight(1f))
            if (next) AppIcon("chevron_right", tint = p.secondText)
        }
    }
}
