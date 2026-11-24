package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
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

/**
 * The register's file actions are list rows in one card (the kit's ListCard), as on web. A row is 44 dp or taller,
 * fills the card, two rows are 12 dp apart, and a save in progress turns its rows off (disabled, not only a colour).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w393dp-h851dp")
class FileRowTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() = TestShared.install()

    @Test fun fileActionsAreRowsInACardAndASaveTurnsThemOff() {
        var taps = 0
        rule.setContent {
            ProvideAppPalette {
                ListCard(androidx.compose.ui.Modifier.testTag("files")) {
                    FileRow("Export CSV", enabled = true) { taps++ }
                    FileRow("Save a copy", enabled = false, divider = true) { taps++ }
                }
            }
        }
        val card = rule.onNodeWithTag("files").fetchSemanticsNode().boundsInRoot
        val on = rule.onNodeWithText("Export CSV").assertIsEnabled().fetchSemanticsNode().boundsInRoot
        val off = rule.onNodeWithText("Save a copy").assertIsNotEnabled().fetchSemanticsNode().boundsInRoot
        val gap = (off.top - on.bottom) / rule.density.density
        assertTrue("rows are $gap dp apart (needs 12)", gap >= 11.5f)
        assertTrue("row is ${on.height / rule.density.density} dp tall", on.height >= 44f * rule.density.density)
        assertTrue("row fills the card", on.left - card.left <= 1f && card.right - on.right <= 1f)
        rule.onNodeWithText("Export CSV").performClick()
        rule.onNodeWithText("Save a copy").performClick()
        assertEquals(1, taps)
    }
}


