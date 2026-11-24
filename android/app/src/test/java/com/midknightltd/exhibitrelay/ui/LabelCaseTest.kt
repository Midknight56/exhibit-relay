package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.midknightltd.exhibitrelay.logic.TestShared
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Section labels read as the iPhone and the board draw them: bold, in sentence case, in the text colour. They were
 * small capitals ("CARD TEXT") on Android.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w393dp-h851dp")
class LabelCaseTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() = TestShared.install()

    @Test fun aSectionLabelIsInSentenceCase() {
        rule.setContent { ProvideAppPalette { SectionTitle("Card text") } }
        rule.onNodeWithText("Card text").assertExists()
        rule.onAllNodesWithText("CARD TEXT").assertCountEquals(0)
    }
}
