package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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

/** Where the number starts inside a tag. A name under a tag starts here too. */
internal val TagNumberX = TagPaperIn + TagPad + TagDot + TagDotGap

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
internal fun NumberTag(number: String, duplicate: Boolean = false) {
    val er = ErColors.current
    Box(contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier.padding(start = TagPaperIn).clip(TagShape).background(er.tagPaper)
                .padding(start = TagPad, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TagDotGap),
        ) {
            Box(Modifier.size(TagDot).background(er.tagInk, CircleShape))
            Text(S("object.number_tag", "number" to number), modifier = Modifier.testTag("tag-num"),
                style = TextStyle(fontFamily = ErFonts.type, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 20.sp, color = er.tagInk))
        }
        Box(Modifier.size(TagRing).testTag("tag-ring").background(Tokens.p.surface, CircleShape)
            .border(if (duplicate) 2.dp else 1.5.dp, if (duplicate) er.duplicate else Tokens.p.line, CircleShape))
    }
}

/** A tag with the object name under it; the name starts where the number starts. */
@Composable
internal fun TaggedName(number: String, name: String, duplicate: Boolean = false, heading: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NumberTag(number, duplicate)
        Box(Modifier.padding(start = TagNumberX).testTag("tag-name")) {
            Text(name, color = Tokens.p.text, style = if (heading) Type.title else Type.bodyBold)
        }
    }
}
