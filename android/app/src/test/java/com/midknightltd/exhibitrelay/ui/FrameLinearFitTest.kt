package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h640dp", fontScale = 2f)
class FrameLinearFitTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        TestShared.install()
        LinearFont.on(2f)
    }

    @After fun tearDown() { LinearFont.off() }

    @Test fun appNameAndListRowDoNotCutOrSplitAt320Dp() {
        // At 200%, the full title needs more than the 252 dp left beside the mark.
        // The full row name is a single word wider than the 288 dp inside the row.
        val title = "Exhibit Relay Register"
        val rowName = "Thermohygrograph"
        rule.setContent {
            Column(Modifier.width(320.dp)) {
                TopBar(title = title, syncWords = S("chip.saved_here"), onOpenLedger = {})
                ListCard { ListRow(name = rowName) }
            }
        }

        CaptureKit.save(rule, "er-port-frame-linear-fit")
        val titleLayout = layout(title)
        val rowLayout = layout(rowName)
        val text = rowLayout.layoutInput.text.text
        val splitWord = (0 until rowLayout.lineCount - 1).any { line ->
            val end = rowLayout.getLineEnd(line, visibleEnd = false)
            end in 1 until text.length && !text[end - 1].isWhitespace() && !text[end].isWhitespace()
        }
        val errors = buildList {
            if (titleLayout.lineCount != 1) add("TopBar title wraps onto another line")
            if (titleLayout.isLineEllipsized(0)) add("TopBar title ends in an ellipsis")
            if (splitWord) add("ListRow name splits a word across lines")
        }
        assertTrue(errors.isEmpty(), errors.joinToString())
    }

    private fun layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(results)) }
        return results.single()
    }
}
