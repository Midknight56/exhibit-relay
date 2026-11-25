package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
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
@Config(qualifiers = "w320dp-h640dp", fontScale = 2f)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HintFieldRoomTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        TestShared.install()
        LinearFont.on(2f)
    }

    @After fun tearDown() { LinearFont.off() }

    @Test fun wrappedTextHasTwelveDpAboveAndBelowInsideTheBorder() {
        val value = "Brass compass in a wooden case with a glass lid, stored on the top shelf beside the display cabinet"
        rule.setContent {
            Box(Modifier.width(320.dp)) {
                HintField(
                    label = "Object description",
                    value = value,
                    onValueChange = {},
                    placeholder = "",
                )
            }
        }

        CaptureKit.save(rule, "er-port-hint-field-room")
        val textNode = rule.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        textNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        assertTrue(layouts.single().lineCount >= 3, "Test value should wrap to at least three lines")

        // The text field spans the height of the border and centres the text. Its bounds
        // also let this check measure the old field, before the border had a tag.
        val border = rule.onAllNodesWithTag("hint-field-border", useUnmergedTree = true)
            .fetchSemanticsNodes().singleOrNull()?.boundsInRoot ?: textNode.boundsInRoot
        val room = (border.height - layouts.single().size.height) / rule.density.density
        assertTrue(room >= 24f, "The box has only $room dp of room around the text (needs 12 above and 12 below)")
    }
}
