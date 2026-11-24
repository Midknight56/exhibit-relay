package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.midknightltd.exhibitrelay.logic.TestShared
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * The lead's 24 Nov 2026 look (walk step 10, Move to): a picker drew a button inside an outlined box, so two borders
 * that did not line up. A picker is one field: its tap target is the field itself (same bounds), with the value inside.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w393dp-h851dp")
class PickerFieldTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() = TestShared.install()

    @Test fun aPickerIsOneFieldWhoseTapTargetIsTheField() {
        var picked = "none"
        rule.setContent {
            ProvideAppPalette { RegisterPicker("Move to", picked, listOf("none" to "No place set.", "b2" to "Shelf B2")) { picked = it } }
        }
        val field = rule.onNodeWithTag("picker-field").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val buttons = rule.onAllNodes(SemanticsMatcher("is a button") { it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
            .fetchSemanticsNodes()
        assertEquals("one tap target in the picker", 1, buttons.size)
        val target = buttons.single().boundsInRoot
        for ((name, a, b) in listOf(Triple("left", target.left, field.left), Triple("top", target.top, field.top),
            Triple("right", target.right, field.right), Triple("bottom", target.bottom, field.bottom))) {
            assertTrue("tap target $name is ${a - b} px from the field's", abs(a - b) <= 0.5f)
        }
        rule.onNodeWithText("No place set.").assertIsDisplayed()
        rule.onNodeWithTag("picker-field").performClick()
        rule.onNodeWithText("Shelf B2").performClick()
        rule.waitForIdle()
        assertEquals("b2", picked)
        assertEquals(1, rule.onAllNodesWithTag("picker-field").fetchSemanticsNodes().size)
    }
}
