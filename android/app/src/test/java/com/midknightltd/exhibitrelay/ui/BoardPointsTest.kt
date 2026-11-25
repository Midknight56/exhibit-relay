package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import com.midknightltd.exhibitrelay.data.saveCard
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Points of the 24 Nov 2026 Exhibit Relay board that the iPhone already draws: the Review card's Fields heading is the
 * serif title face at 20, and the Register opens with Import, Locations and History as buttons above Filter.
 * (Android has no per field Edit and Approve: its fields are always editable, with one Approve card.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w393dp-h851dp")
class BoardPointsTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    private fun show(screen: (DebugWorld) -> Screen) {
        val world = DebugWorld(scope)
        Seed.workspace(world.core)
        val target = screen(world)
        rule.setContent { ExhibitRelayApp(world.core, target) }
        rule.waitForIdle()
    }

    @Test fun theFieldsHeadingIsTheSerifTitleFaceAtTwenty() {
        show { world -> Screen.Review(assertNotNull(world.core.saveCard("2026.14.3\nBrass ship compass")).id) }
        val node = rule.onNodeWithText("Fields").fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val style = results.single().layoutInput.style
        assertEquals(Faces.serif, style.fontFamily)
        assertEquals(20.sp, style.fontSize)
    }

    @Test fun importLocationsAndHistoryAreButtonsAboveFilter() {
        show { Screen.Register() }
        val filter = rule.onNodeWithText("Filter").fetchSemanticsNode().boundsInRoot
        val buttons = listOf("Import", "Locations", "History").map { name ->
            rule.onNode(hasText(name) and hasClickAction()).assertExists().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(buttons.all { it.bottom <= filter.top }, "the buttons end at ${buttons.map { it.bottom }}, Filter starts at ${filter.top}")
        assertEquals(1, buttons.map { it.top }.distinct().size, "the three buttons share a row: tops ${buttons.map { it.top }}")
    }
}
