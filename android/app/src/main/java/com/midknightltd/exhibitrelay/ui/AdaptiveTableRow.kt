package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

// The pieces a line may not be broken inside: a space ends one, and so does a hyphen that no digit follows, so
// "name-2.5-quick-small" is "name-2.5-", "quick-" and "small".
private val tableWords = Regex("""(?:[^\s-]|-(?=\d))+-?|-""")

// Android keeps a hyphenated name on one line or cuts it anywhere. A zero width space (it draws nothing) after each such
// hyphen lets the line break there instead.
private val breakableHyphen = Regex("""-(?=[^\s\d])""")
private fun withBreaks(text: String) = text.replace(breakableHyphen, "-​")

@Composable
internal fun CloudModelName(name: String, style: TextStyle, color: Color) {
    Text(withBreaks(name), Modifier.fillMaxWidth().asWritten(name), style = style, color = color)
}

@Composable
internal fun AdaptiveTableRow(
    label: String,
    value: String,
    valueStyle: TextStyle = AppType.body,
    valueColor: Color = AppTheme.pal.text,
    numeric: Boolean = false,
    stackedValueLabel: String? = null,
    labelStyle: TextStyle = AppType.bodyBold,
    labelColor: Color = AppTheme.pal.text,
    between: Dp = Tokens.gap,
) {
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    fun width(text: String, style: TextStyle) = measure.measure(text, style, softWrap = false).size.width
    fun wordWidth(text: String, style: TextStyle) = tableWords.findAll(text).maxOfOrNull { width(it.value, style) } ?: 0

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labelWidth = if (numeric) wordWidth(label, labelStyle) else width(label, labelStyle)
        val valueWidth = if (numeric) width(value, valueStyle) else wordWidth(value, valueStyle)
        val gap = with(density) { between.roundToPx() }
        if (labelWidth + gap + valueWidth <= constraints.maxWidth) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(between)) {
                Text(label, Modifier.then(if (numeric) Modifier.weight(1f) else Modifier), color = labelColor, style = labelStyle)
                Text(
                    withBreaks(value),
                    Modifier.then(if (numeric) Modifier else Modifier.weight(1f)).asWritten(value),
                    color = valueColor, style = valueStyle, softWrap = !numeric,
                )
            }
        } else {
            val first = if (stackedValueLabel == null) "$label:" else label
            val second = if (stackedValueLabel == null) value else "$stackedValueLabel: $value"
            fun fit(text: String, style: TextStyle): TextStyle {
                var fitted = style
                // Keep a long value on screen when even a full line is too narrow for it.
                repeat(6) {
                    val wide = wordWidth(text, fitted)
                    if (wide <= constraints.maxWidth || constraints.maxWidth == 0) return fitted
                    val scale = constraints.maxWidth.toFloat() / wide * 0.98f
                    fitted = fitted.copy(fontSize = fitted.fontSize * scale, lineHeight = fitted.lineHeight * scale)
                }
                return fitted
            }
            Column(verticalArrangement = Arrangement.spacedBy(Tokens.inner)) {
                Text(
                    withBreaks(first), Modifier.asWritten(first), color = labelColor, style = fit(first, labelStyle),
                )
                Text(
                    withBreaks(second), Modifier.asWritten(second), color = valueColor, style = fit(second, valueStyle),
                )
            }
        }
    }
}
