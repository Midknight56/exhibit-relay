package com.midknightltd.exhibitrelay.ui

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
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

// The judge steps say a drafted description shows which side answered, as every other model answer does. It showed only
// "Draft".
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h1400dp-xhdpi")
class DraftSourceTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val words = "Blue bowl kept with the register."

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() { LinearFont.off(); scope.cancel() }

    /** The record screen of one approved object, after "Draft description", with the phone's model or only the cloud. */
    private fun askDraft(onDevice: Boolean): Core {
        val world = DebugWorld(
            scope,
            device = FakeDeviceControl(if (onDevice) DeviceStatus.AVAILABLE else DeviceStatus.UNAVAILABLE),
            world = FakeWorld(deviceAvailable = onDevice, online = !onDevice),
            online = !onDevice,
            answers = listOf(FakeAnswer(F4, onSide = if (onDevice) "ON_DEVICE" else "IN_CLOUD", text = """{"draft":"$words"}""")),
        )
        val core = world.core
        scope.launch { core.start() }
        rule.waitForIdle()
        Seed.workspace(core)
        if (!onDevice) {
            core.answerEligibility(true, "US")
            core.setCloudHelp(true)
        }
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        val record = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(record.id))
        rule.setContent { ExhibitRelayApp(core, Screen.ObjectDetail(record.id)) }
        rule.waitForIdle()
        rule.onNode(hasText(S("object.draft_description")) and hasClickAction()).performScrollTo().performClick()
        if (!onDevice) {
            val send = hasText(S("up.send")) and hasClickAction()
            rule.waitUntil(10_000) { rule.onAllNodes(send).fetchSemanticsNodes().isNotEmpty() }
            rule.onNode(send).performScrollTo().performClick()
        }
        // The draft is on screen: only then is a missing label the label's own fault.
        rule.waitUntil(10_000) { rule.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty() }
        return core
    }

    @Test fun aDraftWrittenOnTheDeviceSaysSo() {
        askDraft(onDevice = true)
        rule.onNodeWithText(S("chip.device")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(S("chip.cloud")).assertDoesNotExist()
        // Typing over the draft makes it the person's own words: the label goes with the "Draft" chip.
        rule.onNode(hasText(words) and hasSetTextAction()).performScrollTo().performTextReplacement("My own words")
        rule.onNodeWithText(S("chip.device")).assertDoesNotExist()
    }

    @Test fun aDraftWrittenInTheCloudSaysSo() {
        val core = askDraft(onDevice = false)
        rule.onNodeWithText(S("chip.cloud")).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(S("chip.device")).assertDoesNotExist()
        val record = core.registerRecords().objects.single()
        val place = assertNotNull(core.addPlace("Shelf B2"))
        rule.runOnIdle { assertEquals(null, core.moveRegisterObject(record.id, place.id)) }
        rule.onNodeWithText(S("object.approve")).performScrollTo().performClick()
        rule.onNodeWithText(S("object.approve")).assertDoesNotExist()
        rule.onNodeWithText(S("object.draft")).assertDoesNotExist()
        rule.onNode(hasText(words) and hasSetTextAction()).assertExists()
        val approved = core.registerRecords().objects.single()
        assertEquals(words, approved.description)
        assertEquals("approved", approved.description_state)
        assertEquals(place.id, approved.place_id)
    }

    @Test fun aDownloadableModelIsOfferedWhenDraftingWithoutCloud() {
        val core = DebugWorld(scope, online = false, device = FakeDeviceControl(DeviceStatus.DOWNLOADABLE)).core
        Seed.workspace(core)
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        val record = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(record.id))
        rule.setContent { ExhibitRelayApp(core, Screen.ObjectDetail(record.id)) }
        rule.onNode(hasText(S("object.draft_description")) and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText("Get the model").assertIsDisplayed()
        rule.onNodeWithText("No usable description came back.").assertDoesNotExist()
    }

    private fun picture(name: String) {
        LinearFont.on(2f)
        askDraft(onDevice = true)
        val chip = rule.onNodeWithText(S("chip.device")).performScrollTo()
        val right = chip.fetchSemanticsNode().boundsInRoot.right
        assertTrue(right <= rule.onRoot().fetchSemanticsNode().boundsInRoot.right + 0.5f, "the label runs past the screen")
        // The picture shows the whole card: the next heading comes up from below it, and the label stays in view.
        rule.onNodeWithText(S("object.links")).performScrollTo()
        chip.assertIsDisplayed()
        CaptureKit.save(rule, "draft-source/android-$name")
    }

    @Config(qualifiers = "w320dp-h760dp-notnight", fontScale = 2f) @Test fun at320Light() = picture("320-light")
    @Config(qualifiers = "w320dp-h760dp-night", fontScale = 2f) @Test fun at320Dark() = picture("320-dark")
}
