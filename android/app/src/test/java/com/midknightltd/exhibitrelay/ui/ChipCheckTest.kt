package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A chosen chip shows a check icon (from the kit icon set) before its words, not the letter v, and still says
 * "selected" to a screen reader. The tour's first page has no small app mark above its title, as on web.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w393dp-h851dp")
class ChipCheckTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun theChosenChipDrawsACheckIconAndStaysSelected() {
        rule.setContent {
            ProvideAppPalette {
                ChoiceRow(label = "What goes up", options = listOf("model" to "Model", "sync" to "Sync"), selected = "model", onSelect = {})
            }
        }
        rule.onNodeWithText("Model").assertIsSelected()
        val texts = rule.onAllNodes(androidx.compose.ui.test.hasText("Model", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        assertTrue("the chip's words are $texts, not 'v  Model'", texts.all { it == "Model" })
        assertEquals("one check icon, on the chosen chip", 1, rule.onAllNodesWithTag("chip-check", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun theTourFirstPageHasNoAppMarkAboveItsTitle() {
        val core = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(online = true, deviceAvailable = true), online = true).core
        rule.setContent { ExhibitRelayApp(core) }
        rule.waitUntil(20_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("From a box to a register.", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("app mark on the tour", 0, rule.onAllNodes(hasTestTag("app-mark"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
