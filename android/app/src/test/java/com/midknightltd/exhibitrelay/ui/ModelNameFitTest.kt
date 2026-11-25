package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.answerEligibility
import com.midknightltd.exhibitrelay.data.setCloudHelp
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.preview.Payload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h640dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ModelNameFitTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After fun tearDown() = scope.cancel()

    private fun showSheet() {
        TestShared.install()
        RuntimeEnvironment.setFontScale(2f)
        val world = DebugWorld(scope)
        runBlocking { world.core.start() }
        world.core.answerEligibility(true, "JM")
        world.core.setCloudHelp(true)
        world.core.sheetFlow.value = Core.SheetRequest(
            Payload("model_test", "A short test prompt."),
            CompletableDeferred<Decision>(),
        )
        rule.setContent { ProvideAppPalette { UpSheetHost(world.core) } }
        rule.waitForIdle()
    }

    // A true 200%: every size doubles, as on Android 13 and older (newer Android grows large text less).
    private fun checkModelFits(picture: String) {
        LinearFont.on(2f)
        try { measureSheet(picture) } finally { LinearFont.off() }
    }

    private fun measureSheet(picture: String) {
        showSheet()
        val model = "gemini-3.5-flash-lite"
        // The sheet is taller than a small phone at this text size: bring the model row into view first.
        // The label reads "Model" beside its value and "Model:" above it.
        rule.onNode(hasText("Model") or hasText("Model:")).performScrollTo()
        val node = rule.onNodeWithText(model).assertIsDisplayed()
        val bounds = node.fetchSemanticsNode().boundsInRoot
        // The name's own node and everything around it: no sideways scroll may hide a part of it.
        var holder: SemanticsNode? = node.fetchSemanticsNode()
        while (holder != null) {
            assertFalse("model requires sideways scrolling", holder.config.contains(SemanticsProperties.HorizontalScrollAxisRange))
            holder = holder.parent
        }
        assertTrue("model begins past the screen edge: $bounds", bounds.left >= 0f)
        assertTrue("model ends past the screen edge: $bounds", bounds.right <= 320f * rule.density.density)

        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val layout = layouts.single()
        assertEquals(2f, layout.layoutInput.density.fontScale)
        assertFalse("model text is ellipsized", (0 until layout.lineCount).any(layout::isLineEllipsized))
        assertFalse("model text exceeds its line limit", layout.multiParagraph.didExceedMaxLines)
        val drawn = layout.layoutInput.text.text
        assertEquals("the full model name must be laid out", drawn.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))
        assertEquals("the drawn words are the model name", model, drawn.replace("​", ""))
        assertTrue("model text starts outside its layout", (0 until layout.lineCount).all { layout.getLineLeft(it) >= 0f })
        assertTrue("model text ends outside its layout", (0 until layout.lineCount).all { layout.getLineRight(it) <= layout.size.width + 1f })

        val lines = (0 until layout.lineCount).map { drawn.substring(layout.getLineStart(it), layout.getLineEnd(it)).replace("​", "") }
        for (line in lines.dropLast(1)) assertTrue("a line ends inside a word of the model name: $lines", line.endsWith("-"))
        CaptureKit.save(rule, picture)
    }

    @Config(qualifiers = "w320dp-h640dp", fontScale = 2f)
    @Test fun lightSheetShowsTheWholeModelName() = checkModelFits("../../../docs/receipts/ui-overhaul/model-name-fit-light")

    @Config(qualifiers = "w320dp-h640dp-night", fontScale = 2f)
    @Test fun darkSheetShowsTheWholeModelName() = checkModelFits("../../../docs/receipts/ui-overhaul/model-name-fit-dark")
}
