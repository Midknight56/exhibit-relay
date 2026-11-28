package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.createComposeRule
import com.midknightltd.exhibitrelay.data.F2
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.gate.DeviceStatus
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Android bad walk in docs/JUDGES.md: no signal and no model, the card typed by hand, a value that is not on the
 * card refused, then the card's own words approved. The refusal was switched off once and this walk failed
 * (docs/receipts/judge-walk-guards.txt).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-xxhdpi")
class JudgeWalkBadTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var walk: AndroidJudgeWalk

    @Before fun setUp() {
        TestShared.install()
        walk = AndroidJudgeWalk(rule, "android-bad")
    }

    @After fun tearDown() = walk.stop()

    @Test fun findFieldsShowsHintsForEmptyValues() = with(walk) {
        start(device = DeviceStatus.AVAILABLE, online = true, answers = listOf(
            FakeAnswer(F2, match = "Watch stand", text = """{
                "number":{"value":"62.18.1","quote":"62.18.1"},
                "object_name":{"value":"Watch stand","quote":"Watch stand"},
                "date_received":{"value":"1962","quote":"Rogers Fund, 1962"},
                "description":{"value":"Ivory, 1800–1820","quote":"Ivory, 1800–1820"},
                "location_note":{"value":"","quote":""},
                "donor_present":false
            }"""),
        ))
        tour()
        fill(S("register_setup.workspace_name"), "Harbour museum")
        press(S("register_setup.start"))
        press(S("workspace.add_cards"))
        press(S("capture.type"))
        fill(S("capture.card_text"), "62.18.1\nWatch stand\nIvory, 1800–1820\nRogers Fund, 1962")
        press(S("capture.save"))
        see(S("card_review.title"))
        rule.onNodeWithText("No date on the card.").assertDoesNotExist()
        press(S("up.feature_f2_fields"))
        see(S("card_review.proposal"))
        rule.onNodeWithText("No date on the card.").assertExists()
        rule.onNodeWithText("Not on the card.").assertExists()
        rule.onNodeWithText(S("reason.value_refused")).assertDoesNotExist()
        Unit
    }

    @Test fun offlineWithNoModelATypedValueNotOnTheCardIsRefused() = with(walk) {
        start(device = DeviceStatus.UNAVAILABLE, online = false)
        tour()
        fill(S("register_setup.workspace_name"), "Harbour museum")
        press(S("register_setup.start"))
        step(1, "type the card offline") {
            press(S("workspace.add_cards"))
            see(S("capture.model_missing"))
            press(S("capture.type"))
            fill(S("capture.card_text"), "2026.14.3\nBrass ship compass\nShelf B2")
            press(S("capture.save"))
            see(S("card_review.title"))
        }
        step(2, "a value not on the card") {
            fill(S("field.number"), "2026.14.3")
            fill(S("field.object_name"), "Silver pocket watch")
            press(S("card_review.approve_card"))
            see(S("reason.value_refused"))
        }
        check(rule.onAllNodes(hasText(S("card_review.approve_card")) and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
        step(3, "the card's own words") {
            fill(S("field.object_name"), "Brass ship compass")
            press(S("card_review.approve_card"))
            see(S("object.title"))
            see("Brass ship compass")
        }
    }

    // Found on the emulator (no model, Cloud help off): Find fields set its message at the bottom of the screen, four
    // screens down, so the press looked like it did nothing. Web and iPhone show it under the button.
    @Test fun findFieldsWithNoModelSaysSoUnderTheButton() = with(walk) {
        start(device = DeviceStatus.UNAVAILABLE, online = false)
        tour()
        fill(S("register_setup.workspace_name"), "Harbour museum")
        press(S("register_setup.start"))
        press(S("workspace.add_cards"))
        press(S("capture.type"))
        fill(S("capture.card_text"), "2026.14.3\nBrass ship compass\nShelf B2")
        press(S("capture.save"))
        see(S("card_review.title"))
        press(S("up.feature_f2_fields"))
        rule.waitForIdle()
        rule.onNodeWithText(S("reason.fields_refused")).assertIsDisplayed()
        Unit
    }
}
