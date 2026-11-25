package com.midknightltd.exhibitrelay.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import java.io.File

/** The phones the screens must fit: small and common sizes from the last five years, in dp. */
/** fontScale 2.0 is the largest font size in Android settings: no text may be cut there either. */
data class Phone(val name: String, val w: Int, val h: Int, val fontScale: Float = 1f)

val PHONES = listOf(
    Phone("small-360x640", 360, 640),
    Phone("pixel4a-393x851", 393, 851),
    Phone("galaxyA51-412x915", 412, 915),
    Phone("small-360x640-font200", 360, 640, 2f),
)

object CaptureKit {
    val dir: File = File(System.getProperty("captures.dir") ?: "build/captures")

    fun save(rule: ComposeContentTestRule, name: String, rootMatcher: SemanticsMatcher? = null) {
        val root = rootMatcher?.let { rule.onNode(it) } ?: rule.onRoot()
        val bmp = root.captureToImage().asAndroidBitmap()
        val f = File(dir, "$name.png")
        f.parentFile?.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The layout rules, measured on the live tree, in dp. Each problem names the control.
     * Touch size at least 48; every control 16 from the screen's left and right edges; text inside its button with
     * 8 of padding on each side; controls never overlap; neighbours on one row at least 12 apart.
     */
    fun layoutProblems(rule: ComposeContentTestRule, widthDp: Int, density: Float, rootMatcher: SemanticsMatcher? = null): List<String> {
        val root = (rootMatcher?.let { rule.onNode(it, useUnmergedTree = true) }
            ?: rule.onRoot(useUnmergedTree = true)).fetchSemanticsNode()
        val out = mutableListOf<String>()
        val clickable = mutableListOf<SemanticsNode>()
        // Only controls a person can reach: a control hidden by clearAndSetSemantics (the screen behind an open sheet,
        // under its scrim) is gone from the merged tree, as from the screen reader, so it is not measured.
        val reachable = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any node") { true }).fetchSemanticsNodes().map { it.id }.toSet()
        fun walk(n: SemanticsNode) {
            if (n.config.contains(SemanticsActions.OnClick) && n.boundsInRoot.width > 0 && n.id in reachable) clickable += n
            if (!n.config.isClearingSemantics) n.children.forEach { walk(it) }
        }
        walk(root)
        fun dp(r: Rect) = Rect(r.left / density, r.top / density, r.right / density, r.bottom / density)
        fun name(n: SemanticsNode): String = n.config.getOrNull(SemanticsProperties.TestTag)
            ?: textOf(n) ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "node ${n.id}"
        val screen = dp(root.boundsInRoot)
        // The whole control, even the part a scroll edge hides: a control half under the footer is still 48 tall.
        fun whole(n: SemanticsNode): Rect = dp(Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat())))
        for (n in clickable) {
            val seen = dp(n.boundsInRoot)
            if (seen.width <= 0f || seen.height <= 0f) continue
            val b = whole(n)
            val label = name(n)
            if (b.height < 47.5f || b.width < 47.5f) out += "$label: touch size ${b.width.toInt()}x${b.height.toInt()} (needs 48)"
            if (!inSideScroll(n) && (b.left < 15.5f || b.right > widthDp - 15.5f)) out += "$label: ${b.left.toInt()} / ${(widthDp - b.right).toInt()} from the edges (needs 16)"
            for (t in textNodes(n)) {
                val tb = whole(t)
                if (tb.width <= 0f || t.boundsInRoot.height <= 0f) continue
                // A text box can fill a row even when the words only use part of it.
                for (layout in textLayouts(t)) {
                    val lines = (0 until layout.lineCount).filter { line ->
                        layout.getLineEnd(line, visibleEnd = true) > layout.getLineStart(line)
                    }
                    if (lines.isEmpty()) continue
                    val left = tb.left + lines.minOf(layout::getLineLeft).coerceIn(0f, layout.size.width.toFloat()) / density
                    val right = tb.left + lines.maxOf(layout::getLineRight).coerceIn(0f, layout.size.width.toFloat()) / density
                    if (left - b.left < 7.5f || b.right - right < 7.5f) {
                        out += "$label: \"${layout.layoutInput.text}\" is ${(left - b.left).toInt()} / ${(b.right - right).toInt()} inside (needs 8)"
                    }
                }
            }
        }
        val pairs = clickable.filter { dp(it.boundsInRoot).let { b -> b.bottom > screen.top && b.top < screen.bottom } }
        for (i in pairs.indices) for (j in i + 1 until pairs.size) {
            val a = pairs[i]; val c = pairs[j]
            if (isAncestor(a, c) || isAncestor(c, a)) continue
            val ra = dp(a.boundsInRoot); val rc = dp(c.boundsInRoot)
            val overlapX = minOf(ra.right, rc.right) - maxOf(ra.left, rc.left)
            val overlapY = minOf(ra.bottom, rc.bottom) - maxOf(ra.top, rc.top)
            if (overlapX > 0.5f && overlapY > 0.5f) out += "${name(a)} overlaps ${name(c)}"
            else if (overlapY > 0.5f && -overlapX < 11.5f) out += "${name(a)} and ${name(c)}: ${(-overlapX).toInt()} apart on one row (needs 12)"
            else if (overlapX > 0.5f && -overlapY < 11.5f) out += "${name(a)} and ${name(c)}: ${(-overlapY).toInt()} apart in one column (needs 12)"
        }
        // No raw date on screen: every date reads like "Tue 17 Nov".
        fun allNodes(n: SemanticsNode): List<SemanticsNode> =
            listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { allNodes(it) }
        val tree = allNodes(root)
        for (t in tree.mapNotNull(::textOf)) if (Regex("""\b\d{4}-\d{2}-\d{2}""").containsMatchIn(t)) out += "raw date on screen: \"$t\""
        // Text is cut when the line limit hides it or a line ends in an ellipsis.
        for (n in tree) {
            for (r in textLayouts(n)) {
                val cut = r.multiParagraph.didExceedMaxLines || (0 until r.lineCount).any { r.isLineEllipsized(it) }
                if (cut) out += "cut text: \"${r.layoutInput.text}\""
                // A word broken in two across lines ("Trou / sers") is as bad as a cut one.
                val t = r.layoutInput.text.text
                for (line in 0 until r.lineCount - 1) {
                    val end = r.getLineEnd(line)
                    if (end !in 1 until t.length || !t[end - 1].isLetterOrDigit() || !t[end].isLetterOrDigit()) continue
                    // An id of 14 or more characters (a model name, a job id) is not a word and may break anywhere.
                    val word = Regex("""\S+""").findAll(t).first { end in it.range }.value
                    if (word.length < 14) out += "word split across lines: \"$t\""
                }
            }
        }
        out += a11yProblems(rule, density, rootMatcher)
        out += contrastProblems(rule, rootMatcher)
        return out.distinct()
    }

    /**
     * Drawn text stands out from what is behind it, measured on the pixels (WCAG 2.2 1.4.3): 4.5 to 1 or more, 3 to 1
     * for large text (24 sp, or 18.66 sp bold). The ground is the commonest colour in the text's box; the ink is the
     * colour there, seen on 3 pixels or more (any pixel when none is), that stands out most. Not measured: a control that is off, a text cut by a
     * scroll edge, and the screen behind an open sheet (a node tagged "...-sheet"). A palette test cannot catch a text
     * drawn in a colour no pair lists: "Ready to send." in a chip's fill on a white card was 1.05 to 1.
     */
    fun contrastProblems(rule: ComposeContentTestRule, rootMatcher: SemanticsMatcher? = null): List<String> {
        val root = (rootMatcher?.let { rule.onNode(it, useUnmergedTree = true) }
            ?: rule.onRoot(useUnmergedTree = true)).fetchSemanticsNode()
        // A box in its own window is photographed by its dialog node: the picture of the window's root shows the
        // screen behind the box.
        val shown = if (rootMatcher == null) rule.onRoot() else rule.onNode(isDialog())
        val picture = shown.captureToImage().asAndroidBitmap()
        val origin = shown.fetchSemanticsNode().boundsInRoot
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
        val nodes = all(root)
        val sheet = nodes.lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("-sheet") == true }
        fun off(n: SemanticsNode): Boolean = n.config.contains(SemanticsProperties.Disabled) || n.parent?.let { off(it) } == true
        val out = mutableListOf<String>()
        for (n in if (sheet != null) all(sheet) else nodes) {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.firstOrNull() ?: continue
            val words = layout.layoutInput.text.text
            if (words.isBlank() || off(n)) continue
            val seenAt = n.boundsInRoot
            if (seenAt.height + 1 < n.size.height || seenAt.width + 1 < n.size.width) continue
            // Where the words are in the picture, which starts at the measured root.
            val box = seenAt.translate(-origin.left, -origin.top)
            val x0 = box.left.toInt().coerceAtLeast(0)
            val x1 = box.right.toInt().coerceAtMost(picture.width)
            val y0 = box.top.toInt().coerceAtLeast(0)
            val y1 = box.bottom.toInt().coerceAtMost(picture.height)
            if (x1 - x0 < 4 || y1 - y0 < 4) continue
            val seen = HashMap<Int, Int>()
            for (y in y0 until y1) for (x in x0 until x1) picture.getPixel(x, y).let { seen[it] = (seen[it] ?: 0) + 1 }
            val ground = seen.maxByOrNull { it.value }!!.key
            // A one letter text ("!") at a low test density is all edge pixels, none seen 3 times: then every colour
            // counts. Text drawn in the ground's own colour leaves only the ground, and reads 1 to 1.
            val others = seen.filterKeys { it != ground }
            val inks = others.filterValues { it >= 3 }.keys.ifEmpty { others.keys }
            val best = inks.maxOfOrNull { com.midknightltd.hybridkit.a11y.Contrast.ratio(it, ground) } ?: 1.0
            val style = layout.layoutInput.style
            val size = if (style.fontSize.isSp) style.fontSize.value else 14f
            val large = size >= 24f || (size >= 18.66f && (style.fontWeight?.weight ?: 400) >= 700)
            val needs = if (large) 3.0 else 4.5
            if (best < needs) out += "\"${words.take(40)}\": ${"%.2f".format(best)} to 1 (needs $needs)"
        }
        return out
    }

    /**
     * TalkBack, on the merged tree (what TalkBack reads): every control and text field says something (its text or a
     * contentDescription), and moving to the next control never jumps to one wholly above it.
     */
    fun a11yProblems(rule: ComposeContentTestRule, density: Float, rootMatcher: SemanticsMatcher? = null): List<String> {
        val out = mutableListOf<String>()
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
        val root = (rootMatcher?.let { rule.onNode(it) } ?: rule.onRoot()).fetchSemanticsNode()
        val controls = all(root).filter {
            (it.config.contains(SemanticsActions.OnClick) || it.config.contains(SemanticsActions.SetText)) &&
                it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f
        }
        fun said(n: SemanticsNode): String = (n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" ").trim()
        fun where(n: SemanticsNode): String = n.config.getOrNull(SemanticsProperties.TestTag)
            ?: said(n).ifEmpty { "${n.config.getOrNull(SemanticsProperties.Role) ?: "control"} at ${(n.boundsInRoot.left / density).toInt()},${(n.boundsInRoot.top / density).toInt()} dp (${n.config.map { it.key.name }.joinToString()})" }
        for (n in controls) if (said(n).isEmpty()) out += "${where(n)}: no TalkBack name (no text and no contentDescription)"
        for (i in 1 until controls.size) {
            val a = controls[i - 1]; val b = controls[i]
            // Back up = the next control sits wholly above this one, not beside it on the same row.
            val up = (a.boundsInRoot.top - b.boundsInRoot.bottom) / density
            if (up > 0f) out += "focus goes back up: ${where(b)} after ${where(a)} (${(up + b.boundsInRoot.height / density).toInt()} dp up)"
        }
        return out
    }

    /** True inside a row that scrolls sideways, where a control may run past the edge on purpose. */
    private fun inSideScroll(n: SemanticsNode): Boolean {
        var p = n.parent
        while (p != null) {
            if (p.config.contains(SemanticsProperties.HorizontalScrollAxisRange)) return true
            p = p.parent
        }
        return false
    }

    private fun textOf(n: SemanticsNode): String? = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
    internal fun textLayouts(n: SemanticsNode): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results
    }

    private fun textNodes(n: SemanticsNode): List<SemanticsNode> =
        n.children.flatMap { c -> (if (c.config.contains(SemanticsProperties.Text)) listOf(c) else emptyList()) + textNodes(c) }
    private fun isAncestor(a: SemanticsNode, c: SemanticsNode): Boolean {
        var p = c.parent
        while (p != null) {
            if (p.id == a.id) return true
            p = p.parent
        }
        return false
    }
}

/**
 * A true 200%: every size doubles, as on Android 13 and older and on the design board. Android 14 and newer scale large
 * text less than that (the system's nonlinear curve, held in Compose's FontScaleConverterFactory), so a unit test at
 * font scale 2.0 alone is the easier case. [on] swaps the curve for a straight line at [scale]; [off] puts it back.
 */
object LinearFont {
    private var saved: androidx.collection.SparseArrayCompat<androidx.compose.ui.unit.fontscaling.FontScaleConverter>? = null

    fun on(scale: Float) {
        if (scale < 1.05f) return
        val factory = androidx.compose.ui.unit.fontscaling.FontScaleConverterFactory
        saved = factory.sLookupTables
        val table = androidx.collection.SparseArrayCompat<androidx.compose.ui.unit.fontscaling.FontScaleConverter>()
        table.put((scale * 100f).toInt(), androidx.compose.ui.unit.fontscaling.FontScaleConverterTable(floatArrayOf(1f, 200f), floatArrayOf(scale, 200f * scale)))
        factory.sLookupTables = table
    }

    fun off() {
        saved?.let { androidx.compose.ui.unit.fontscaling.FontScaleConverterFactory.sLookupTables = it }
        saved = null
    }
}
