package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// Web shows which side answered ("On this device" / "In the cloud") after every model answer, and the judge steps say
// so. Android showed it only on the model screen's Try it.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h1400dp-xhdpi")
class SourceChipShownTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() { LinearFont.off(); scope.cancel() }

    private val answer = """{"number":{"value":"2026.1.1","quote":"2026.1.1"},""" +
        """"object_name":{"value":"Blue bowl","quote":"Blue bowl"},"date_received":{"value":"","quote":""},""" +
        """"description":{"value":"","quote":""},"location_note":{"value":"","quote":""},"donor_present":false}"""

    /** The review screen of one typed card, with the phone's model or only the cloud. */
    private fun review(onDevice: Boolean, cloudHelpOn: Boolean = !onDevice): Core {
        val world = DebugWorld(
            scope,
            device = FakeDeviceControl(if (onDevice) DeviceStatus.AVAILABLE else DeviceStatus.UNAVAILABLE),
            world = FakeWorld(deviceAvailable = onDevice, online = !onDevice),
            online = !onDevice,
            answers = listOf(FakeAnswer(F2, onSide = if (onDevice) "ON_DEVICE" else "IN_CLOUD", text = answer)),
        )
        val core = world.core
        scope.launch { core.start() }
        rule.waitForIdle()
        Seed.workspace(core)
        if (cloudHelpOn) {
            core.answerEligibility(true, "US")
            core.setCloudHelp(true)
        }
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        rule.setContent { ExhibitRelayApp(core, Screen.Review(card.id)) }
        rule.waitForIdle()
        return core
    }

    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun findFields() = rule.onNode(hasText(S("up.feature_f2_fields")) and hasClickAction()).performScrollTo().performClick()

    /** The model's fields are on screen: only then is a missing label the label's own fault. */
    private fun proposed() = rule.waitUntil(10_000) { shows(S("card_review.proposal")) }

    @Test fun theReviewScreenSaysTheDeviceAnswered() {
        review(onDevice = true)
        rule.onNodeWithText(S("chip.device")).assertDoesNotExist()
        findFields()
        proposed()
        rule.onNodeWithText(S("chip.device")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(S("chip.cloud")).assertDoesNotExist()
    }

    @Test fun theReviewScreenSaysTheCloudAnswered() {
        review(onDevice = false)
        findFields()
        val send = hasText(S("up.send")) and hasClickAction()
        rule.waitUntil(10_000) { rule.onAllNodes(send).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(send).performScrollTo().performClick()
        proposed()
        rule.onNodeWithText(S("chip.cloud")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(S("chip.device")).assertDoesNotExist()
    }

    @Test fun firstSendFindsFieldsAfterEnablingCloudHelpInTheSheet() {
        review(onDevice = false, cloudHelpOn = false)
        findFields()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("up-blocked").fetchSemanticsNodes().isNotEmpty() }
        val sheet = hasAnyAncestor(hasTestTag("up-sheet"))
        rule.onNode(sheet and hasText(S("more.cloud")) and hasClickAction()).performScrollTo().performClick()
        rule.onNode(sheet and hasText(S("common.yes")) and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithTag("country-CA").performScrollTo().performClick()
        rule.onNode(sheet and hasText(S("up.continue")) and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithTag("up-payload").assertTextContains("Blue bowl", substring = true)
        rule.onNodeWithTag("up-send").performScrollTo().performClick()
        proposed()
        rule.onNodeWithText(S("chip.cloud")).performScrollTo().assertIsDisplayed()
    }

    @Test fun aReadCardPictureSaysTheDeviceReadIt() {
        rule.setContent { ProvideAppPalette { androidx.compose.foundation.layout.Column { CaptureReadStatus() } } }
        rule.onNodeWithText(S("capture.read")).assertIsDisplayed()
        rule.onNodeWithText(S("chip.device")).assertIsDisplayed()
    }

    private fun capturePicture(name: String) {
        LinearFont.on(2f)
        rule.setContent {
            ProvideAppPalette {
                androidx.compose.foundation.layout.Column(Modifier.background(Tokens.p.background).padding(Tokens.edge)) { CaptureReadStatus() }
            }
        }
        rule.onNodeWithText(S("chip.device")).assertIsDisplayed()
        CaptureKit.save(rule, "source-chip/capture-$name")
    }

    @Config(qualifiers = "w320dp-h760dp-notnight", fontScale = 2f) @Test fun captureAt320Light() = capturePicture("320-light")
    @Config(qualifiers = "w320dp-h760dp-night", fontScale = 2f) @Test fun captureAt320Dark() = capturePicture("320-dark")

    private fun picture(name: String) {
        LinearFont.on(2f)
        review(onDevice = true)
        findFields()
        proposed()
        val chip = rule.onNodeWithText(S("chip.device")).performScrollTo()
        val right = chip.fetchSemanticsNode().boundsInRoot.right
        assertTrue(right <= rule.onRoot().fetchSemanticsNode().boundsInRoot.right + 0.5f, "the label runs past the screen")
        CaptureKit.save(rule, "source-chip/review-$name")
    }

    @Config(qualifiers = "w320dp-h760dp-notnight", fontScale = 2f) @Test fun reviewAt320Light() = picture("320-light")
    @Config(qualifiers = "w320dp-h760dp-night", fontScale = 2f) @Test fun reviewAt320Dark() = picture("320-dark")
}
