package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midknightltd.exhibitrelay.R

// Exhibit Relay's own look (24 Nov 2026 redesign): its fonts, its own colour roles and the number tag.

/** The redesign's own colour roles, generated from shared/tables/theme.json (GeneratedErTheme, app/build.gradle.kts). */
internal data class ErColors(
    val hair: Color,
    val tagPaper: Color,
    val tagInk: Color,
    val tagDevice: Color,
    val duplicate: Color,
    val approved: Color,
) {
    companion object {
        /** A theme file without these roles: shared roles stand in. */
        fun fallback(p: Palette) = ErColors(p.line, p.waiting, p.waitingText, p.deviceChip, p.accent, p.deviceChipText)

        val current: ErColors @Composable get() {
            val p = Tokens.p
            return (if (p.dark) GeneratedErTheme.dark ?: GeneratedErTheme.light else GeneratedErTheme.light) ?: fallback(p)
        }
    }
}

/** The bundled fonts (SIL Open Font License 1.1, listed in NOTICE). The two variable fonts are set by weight. */
internal object ErFonts {
    private fun variable(res: Int, weight: Int) =
        Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

    val sans = FontFamily(variable(R.font.publicsans, 400), variable(R.font.publicsans, 500), variable(R.font.publicsans, 600), variable(R.font.publicsans, 700))
    val serif = FontFamily(variable(R.font.newsreader, 500), variable(R.font.newsreader, 600))
    val type = FontFamily(Font(R.font.courierprime_regular, FontWeight.Normal), Font(R.font.courierprime_bold, FontWeight.Bold))
}

private val TagRing = 14.dp
private val TagPaperIn = 4.dp
private val TagPad = 16.dp
private val TagDot = 7.dp
private val TagDotGap = 8.dp
private val StrungTagDotGap = TagDotGap / 2

/** Where the number starts inside a tag. A name under a tag starts here too. */
internal val TagNumberX = TagPaperIn + TagPad + TagDot + TagDotGap
private val StrungTagNumberX = TagNumberX - TagDotGap + StrungTagDotGap

/** The manila tag's outline: square on the right, a point on the left where the string goes through. */
private object TagShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val tip = with(density) { 10.dp.toPx() }
        return Outline.Generic(Path().apply {
            moveTo(tip, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(tip, size.height); lineTo(0f, size.height / 2); close()
        })
    }
}

/** The number on a manila tag with its string ring. The whole tag, ring included, starts at the content edge. */
@Composable
internal fun NumberTag(
    number: String, duplicate: Boolean = false, ringModifier: Modifier = Modifier, strung: Boolean = false,
) {
    val er = ErColors.current
    val label = S("object.number_tag", "number" to number)
    val style = TextStyle(fontFamily = ErFonts.type, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 20.sp, color = er.tagInk)
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val dotGap = if (strung) StrungTagDotGap else TagDotGap
    val numberStart = if (strung) StrungTagNumberX else TagNumberX
    val minEndPad = if (strung) Tokens.inner else 3.dp
    BoxWithConstraints(contentAlignment = Alignment.CenterStart) {
        // Give the number the space at the right end of the tag when it needs it.
        val labelWidth = with(density) { measure.measure(label, style, softWrap = false).size.width.toDp() }
        val endPad = (maxWidth - numberStart - labelWidth).coerceIn(minEndPad, Tokens.gap)
        Row(
            Modifier.padding(start = TagPaperIn).testTag("tag-paper").clip(TagShape).background(er.tagPaper)
                .padding(start = TagPad, end = endPad, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dotGap),
        ) {
            Box(Modifier.size(TagDot).background(er.tagInk, CircleShape))
            Text(label, modifier = Modifier.testTag("tag-num"), style = style)
        }
        Box(ringModifier.size(TagRing).testTag("tag-ring").background(Tokens.p.surface, CircleShape)
            .border(if (duplicate) 2.dp else 1.5.dp, if (duplicate) er.duplicate else Tokens.p.line, CircleShape))
    }
}

/** A tag with the object name under it; the name starts where the number starts. */
@Composable
internal fun TaggedName(
    number: String, name: String, duplicate: Boolean = false, heading: Boolean = false,
    ringModifier: Modifier = Modifier, strung: Boolean = false,
) {
    val numberStart = if (strung) StrungTagNumberX else TagNumberX
    val endPad = if (strung) Tokens.inner else 0.dp
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NumberTag(number, duplicate, ringModifier, strung)
        Box(Modifier.padding(start = numberStart, end = endPad).testTag("tag-name")) {
            Text(name, color = Tokens.p.text, style = if (heading) Type.title else Type.bodyBold)
        }
    }
}

/** Line breaks as the shared rules count them (web desk.ts lineBreaks). */
private val LineBreaks = Regex("\\r\\n|[\\r\\n\\u0085\\u2028\\u2029]")

/**
 * The card text as a ruled index card, as on web: one ruled line per card line, the words a field quotes in bold, and
 * a donor line tinted with a lock (it stays on the device).
 */
@Composable
internal fun IndexCard(text: String, donorLines: Set<String>, quotes: List<String> = emptyList()) {
    val er = ErColors.current
    val ink = TextStyle(fontFamily = ErFonts.type, fontSize = 16.sp, lineHeight = 22.sp, color = er.tagInk)
    Column(
        Modifier.fillMaxWidth().testTag("index-card").clip(RoundedCornerShape(6.dp)).background(er.tagPaper)
            .border(1.dp, er.hair, RoundedCornerShape(6.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        for (line in text.split(LineBreaks)) {
            val donor = line.isNotBlank() && line in donorLines
            Row(
                Modifier.fillMaxWidth().heightIn(min = 32.dp)
                    .testTag(if (donor) "index-line-donor" else "index-line")
                    .drawBehind { drawLine(er.hair, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
                    .then(if (donor) Modifier.background(er.tagDevice) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (donor) AppIcon("lock", tint = er.tagInk, modifier = Modifier.testTag("index-lock"), size = 16.sp)
                Text(marked(line, quotes, er.tagInk), style = ink, modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun marked(line: String, quotes: List<String>, ink: Color) = buildAnnotatedString {
    val hits = quotes.filter { it.isNotBlank() }
        .flatMap { q -> Regex(Regex.escape(q)).findAll(line).map { it.range }.toList() }
        .sortedBy { it.first }
    var at = 0
    for (r in hits) {
        if (r.first < at) continue
        append(line.substring(at, r.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink)) { append(line.substring(r)) }
        at = r.last + 1
    }
    append(line.substring(at))
}

/** The status pill: a dot in the approved colour when approved, plain otherwise (the word always says it). */
@Composable
internal fun LedgerStatus(status: String, approved: Boolean, modifier: Modifier = Modifier) {
    val er = ErColors.current
    val p = Tokens.p
    Row(
        modifier.clip(RoundedCornerShape(50)).background(p.raised).border(1.dp, p.line, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (approved) Box(Modifier.size(8.dp).background(er.approved, CircleShape))
        Text(status, style = Type.smallBold, color = p.text)
    }
}

/**
 * One register row, as on web: line 1 is the tag with Status and the pill beside it on one centred line, then the
 * name where the number starts, then the details. The whole row opens the record.
 */
@Composable
internal fun LedgerRow(
    number: String, name: String, status: String, approved: Boolean,
    details: List<Pair<String, String>>, onOpen: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .clickable(role = Role.Button, onClick = onOpen).testTag("ledger-row")
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // The status sits beside the tag; on a narrow phone with large text it drops under it, whole.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            NumberTag(number)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(S("object.status"), style = Type.small)
                LedgerStatus(status, approved, Modifier.testTag("ledger-status"))
            }
        }
        Text(name, style = Type.bodyBold, modifier = Modifier.padding(start = TagNumberX))
        for ((label, value) in details) {
            Box(Modifier.padding(start = TagNumberX)) {
                AdaptiveTableRow(
                    label, value, valueStyle = Type.small, valueColor = Tokens.p.secondText,
                    labelStyle = Type.smallBold, labelColor = Tokens.p.secondText, between = 6.dp,
                )
            }
        }
    }
}

/** A ruled list of rows in one card, divided by a hairline. */
@Composable
internal fun Ledger(content: @Composable () -> Unit) {
    val er = ErColors.current
    Column(
        Modifier.fillMaxWidth().testTag("ledger").clip(RoundedCornerShape(10.dp)).background(Tokens.p.surface)
            .border(1.dp, er.hair, RoundedCornerShape(10.dp))
            // With the row's own 8, the content starts 16 in; very large text takes 4 of that back for its width.
            .padding(horizontal = if (largeText()) 4.dp else 8.dp),
    ) { content() }
}

/** The hairline between two ledger rows. */
@Composable
internal fun LedgerRule() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(ErColors.current.hair))
}

/**
 * Duplicate tags hung on one string, as on web: the string runs from the first ring to the last, through every
 * ring, with 12 dp between the tags.
 */
@Composable
internal fun StrungTags(items: List<Pair<String, String>>, onOpen: ((Int) -> Unit)?) {
    val rings = remember { mutableStateMapOf<Int, Offset>() }
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val density = LocalDensity.current
    val er = ErColors.current
    Box(Modifier.fillMaxWidth().onGloballyPositioned { holder[0] = it }) {
        val top = rings[0]
        val bottom = rings[items.lastIndex]
        if (top != null && bottom != null && items.size > 1) with(density) {
            val w = 2.dp
            Box(
                Modifier.offset(x = top.x.toDp() - w / 2, y = top.y.toDp()).width(w).height((bottom.y - top.y).toDp())
                    .testTag("string").background(er.duplicate),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.gap)) {
            items.forEachIndexed { i, (number, name) ->
                val ring = Modifier.onGloballyPositioned { c ->
                    val parent = holder[0] ?: return@onGloballyPositioned
                    val at = parent.localPositionOf(c, Offset(c.size.width / 2f, c.size.height / 2f))
                    if (rings[i] != at) rings[i] = at
                }
                val row = Modifier.fillMaxWidth().testTag("strung-row")
                Box(if (onOpen != null) row.clickable(role = Role.Button) { onOpen(i) } else row) {
                    TaggedName(number, name, duplicate = true, ringModifier = ring, strung = largeText())
                }
            }
        }
    }
}

/** A section heading in the serif title face at 20, as the board sets "Fields" on the Review card. */
@Composable
internal fun SerifHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TextStyle(fontFamily = Faces.serif, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            fontSize = 20.sp, lineHeight = 26.sp, color = Tokens.p.text),
        modifier = modifier.fillMaxWidth().semantics { heading() },
    )
}

/**
 * A second button with tight padding and a small icon, so three sit in one row (the board's Register tools: Import,
 * Locations, History). It wears the kit's button look; the kit's own button keeps its wider padding.
 */
@Composable
internal fun ToolButton(text: String, icon: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val look = buttonLook(ActionKind.Second, true, Tokens.p)
    val shape = RoundedCornerShape(Tokens.corner)
    val raised = LocalLook.current.raisedButtons
    Box(
        modifier = modifier
            .heightIn(min = Tokens.buttonHeight)
            .padding(bottom = 2.dp)
            .semantics { role = Role.Button }
            .then(if (raised) Modifier.clip(shape).background(look.edge).padding(bottom = 2.dp) else Modifier)
            .clip(shape)
            .background(look.fill)
            .border(1.dp, look.edge, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Tokens.inner, vertical = Tokens.inner),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            AppIcon(icon, tint = look.ink, size = 18.sp)
            Text(text = shown(text), style = Type.button, color = look.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.asWritten(text))
        }
    }
}

/** True above 1.3 times text, where some layouts give up their board spacing to keep words whole. */
@Composable
internal fun largeText(): Boolean = LocalDensity.current.fontScale > 1.3f

/**
 * Buttons side by side at equal widths, as the board draws a pair, while every label fits its share on one line.
 * They stack at full width when one does not.
 */
@Composable
internal fun ButtonRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val gap = with(LocalDensity.current) { Tokens.gap.roundToPx() }
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val width = constraints.maxWidth
        if (measurables.isEmpty()) return@Layout layout(width, 0) {}
        val share = (width - gap * (measurables.size - 1)) / measurables.size
        if (measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= share }) {
            val height = measurables.maxOf { it.minIntrinsicHeight(share) }
            val placeables = measurables.map { it.measure(Constraints(share, share, height, height)) }
            layout(width, height) {
                var x = 0
                placeables.forEach { it.placeRelative(x, 0); x += it.width + gap }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints(width, width, 0, Constraints.Infinity)) }
            layout(width, placeables.sumOf { it.height } + gap * (placeables.size - 1)) {
                var y = 0
                placeables.forEach { it.placeRelative(0, y); y += it.height + gap }
            }
        }
    }
}

/**
 * Buttons share the row by the width of their labels. They stack at full width when the row is too narrow.
 */
@Composable
internal fun ToolRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val gap = with(LocalDensity.current) { Tokens.gap.roundToPx() }
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val width = constraints.maxWidth
        if (measurables.isEmpty()) return@Layout layout(width, 0) {}
        val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val total = natural.sum() + gap * (measurables.size - 1)
        if (total <= width) {
            val extra = (width - total) / measurables.size
            val widths = natural.mapIndexed { i, n -> n + extra + if (i == natural.lastIndex) width - total - extra * measurables.size else 0 }
            val height = measurables.mapIndexed { i, m -> m.minIntrinsicHeight(widths[i]) }.max()
            val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints(widths[i], widths[i], height, height)) }
            layout(width, height) {
                var x = 0
                placeables.forEach { it.placeRelative(x, 0); x += it.width + gap }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints(width, width, 0, Constraints.Infinity)) }
            layout(width, placeables.sumOf { it.height } + gap * (placeables.size - 1)) {
                var y = 0
                placeables.forEach { it.placeRelative(0, y); y += it.height + gap }
            }
        }
    }
}
