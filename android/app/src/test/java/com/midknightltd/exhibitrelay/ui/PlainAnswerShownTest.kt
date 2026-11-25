package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// A phone model answered "1. **Circle**" on the model screen's Try it, and the screen showed the asterisks (Pixel,
// 25 Nov 2026). A model's own words are shown as plain text, on Try it and in a drafted description.
@RunWith(RobolectricTestRunner::class)
class PlainAnswerShownTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun tryItShowsTheAnswerWithoutMarkdownMarks() {
        val world = DebugWorld(
            scope,
            device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true),
            answers = listOf(FakeAnswer(feature = MODEL_TEST, text = "1. **Circle**\n2. *Square*")),
        )
        rule.setContent { ScreensModel(world.core, onBack = {}) }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Try it").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Try it").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("try-answer").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("try-answer").assertTextEquals("1. Circle\n2. Square")
    }

    @Test fun aDraftedDescriptionHasNoMarkdownMarks() = runTest {
        val world = DebugWorld(
            backgroundScope,
            device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true, online = false),
            online = false,
            answers = listOf(FakeAnswer(F4, onSide = "ON_DEVICE", text = """{"draft":"**Blue bowl** kept with the *register*."}""")),
        )
        val core = world.core
        core.start()
        assertTrue(core.createRegister("Box", "year.lot.item"))
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        val record = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(record.id))
        assertEquals("Blue bowl kept with the register.", core.draftRegisterDescription(record.id).text)
    }
}
