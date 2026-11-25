package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.logic.Shared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class BoardSetupTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    private fun show() {
        val core = DebugWorld(scope).core
        rule.setContent { ExhibitRelayApp(core) }
    }

    private fun press(key: String) = rule.onNode(hasText(S(key)) and hasClickAction()).performClick()

    private fun openSetup() {
        rule.onNodeWithTag("top-bar").assertDoesNotExist()
        press("common.next")
        press("common.next")
        press("common.start")
        rule.onNodeWithText(S("register_setup.title")).assertExists()
    }

    private fun assertBrandHeader() {
        val inHeader = hasAnyAncestor(hasTestTag("top-bar"))
        val appName = Shared.json("tables/app.json").getValue("app_name").jsonPrimitive.content
        val name = rule.onNode(hasText(appName) and inHeader, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val mark = rule.onNode(hasTestTag("header-app-mark") and inHeader, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val title = rule.onNodeWithText(S("register_setup.title")).fetchSemanticsNode().boundsInRoot
        assertTrue(mark.right < name.left && mark.top < name.bottom && name.top < mark.bottom)
        assertTrue(rule.onNodeWithTag("top-bar").fetchSemanticsNode().boundsInRoot.bottom <= title.top)
        rule.onNodeWithTag("chip:signal", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("chip:sync", useUnmergedTree = true).assertDoesNotExist()
        rule.onNode(hasClickAction() and (inHeader or hasTestTag("top-bar")), useUnmergedTree = true)
            .assertDoesNotExist()
    }

    // The setup button is Start, as on the web and in docs/JUDGES.md.
    @Test fun theSetupButtonSaysStart() {
        show()
        openSetup()
        rule.onNode(hasText("Start") and hasClickAction()).assertExists()
        rule.onNodeWithText("Start my workspace").assertDoesNotExist()
    }

    @Test fun setupGetsHomesBrandRowWithoutStatusOrActions() {
        show()
        openSetup()
        CaptureKit.save(rule, "er-board-setup")
        assertBrandHeader()
        val setupHeader = rule.onNodeWithTag("top-bar").fetchSemanticsNode().boundsInRoot
        rule.onNode(hasContentDescription(S("register_setup.workspace_name")) and hasSetTextAction())
            .performTextReplacement("Harbour museum")
        press("register_setup.start")
        rule.onAllNodesWithText(S("home.title")).onFirst().assertExists()
        val homeHeader = rule.onNodeWithTag("top-bar").fetchSemanticsNode().boundsInRoot
        assertEquals(homeHeader.height, setupHeader.height, 0.5f)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi", fontScale = 2f)
    fun theSetupBrandAndControlsFitAtDoubleTextSize() {
        LinearFont.on(2f)
        try {
            show()
            openSetup()
            assertBrandHeader()
            assertEquals(emptyList(), CaptureKit.layoutProblems(rule, 320, rule.density.density))
        } finally {
            LinearFont.off()
        }
    }
}
