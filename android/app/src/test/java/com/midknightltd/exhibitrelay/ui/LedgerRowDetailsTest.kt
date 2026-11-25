package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.midknightltd.exhibitrelay.logic.TestShared
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// A register row's detail lines are quiet: both the label and the value are in the second text colour, as the board draws
// them, so the object's name stays the strongest line.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class LedgerRowDetailsTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() = TestShared.install()

    private fun colorOf(text: String): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color
    }

    @Test fun detailLinesUseTheSecondTextColour() {
        var second = Color.Unspecified
        rule.setContent {
            ProvideAppPalette {
                second = Tokens.p.secondText
                LedgerRow("2026.14.3", "Brass ship compass", "Approved", true, listOf("Place" to "Shelf B2"), onOpen = {})
            }
        }
        rule.waitForIdle()
        assertEquals("label", second, colorOf("Place"))
        assertEquals("value", second, colorOf("Shelf B2"))
        CaptureKit.save(rule, "er-port-ledger-row-details")
    }
}
