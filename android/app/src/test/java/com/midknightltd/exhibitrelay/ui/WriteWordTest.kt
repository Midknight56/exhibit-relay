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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** While the model writes a description the screen says Writing. It said Reading (25 Nov 2026, seen in a film take). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h1400dp-xhdpi")
class WriteWordTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    private fun shown(words: String) = rule.onAllNodes(hasText(words), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun aDescriptionBeingDraftedSaysWriting() {
        val world = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true, online = false), online = false,
            answers = listOf(FakeAnswer(F4, onSide = "ON_DEVICE", text = "{}", delayMs = 600_000)))
        val core = world.core
        scope.launch { core.start() }
        rule.waitForIdle()
        Seed.workspace(core)
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        val record = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(record.id))
        rule.setContent { ExhibitRelayApp(core, Screen.ObjectDetail(record.id)) }
        rule.waitForIdle()
        rule.onNode(hasText(S("object.draft_description")) and hasClickAction()).performScrollTo().performClick()
        rule.waitUntil(10_000) { shown(S("writing")) || shown(S("common.reading")) }
        assertTrue(shown(S("writing")), "the screen says ${S("common.reading")} while it writes")
        assertTrue(!shown(S("common.reading")))
    }
}
