package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.F2
import com.midknightltd.exhibitrelay.data.answerEligibility
import com.midknightltd.exhibitrelay.data.setCloudHelp
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.preview.Payload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The 390 dp board at normal text size. The layouts made for very large text must not change these.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class NormalSizeTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After fun tearDown() = scope.cancel()
    @Before fun setUp() = TestShared.install()

    private fun bounds(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().fetchSemanticsNode().boundsInRoot
    private fun dp(px: Float) = px / rule.density.density

    @Test fun aDuplicateTagKeepsTheGapBetweenItsDotAndItsNumber() {
        rule.setContent { ProvideAppPalette { StrungTags(listOf("2026.14.3" to "Brass ship compass"), onOpen = null) } }
        rule.waitForIdle()
        CaptureKit.save(rule, "er-normal-size-strung-tag")
        // 16 before the dot, the 7 dot, then 8 to the number, the same as every other tag.
        assertEquals(31f, dp(bounds("tag-num").left - bounds("tag-paper").left), 0.6f)
    }

    @Test fun theDuplicateRecordPickerIsOneLineWhenItFits() {
        rule.setContent {
            ProvideAppPalette {
                Box(Modifier.padding(16.dp)) {
                    RegisterPicker(
                        "Record", "a", listOf("a" to "2026.14.3 · Brass ship compass"),
                        recordValue = "2026.14.3" to "Brass ship compass",
                    ) {}
                }
            }
        }
        rule.waitForIdle()
        CaptureKit.save(rule, "er-normal-size-record-picker")
        assertEquals(48f, dp(bounds("picker-field").height), 1f)
    }

    @Test fun aRegisterRowStartsSixteenInFromTheCardEdge() {
        rule.setContent {
            ProvideAppPalette {
                Ledger { LedgerRow("2026.14.3", "Brass ship compass", "Approved", true, emptyList(), onOpen = {}) }
            }
        }
        rule.waitForIdle()
        CaptureKit.save(rule, "er-normal-size-register-row")
        assertEquals(16f, dp(bounds("tag-ring").left - bounds("ledger").left), 0.6f)
    }

    @Test fun sendAndNotNowAreTheSameWidth() {
        val core = DebugWorld(scope).core
        runBlocking { core.start() }
        core.answerEligibility(true, "US")
        core.setCloudHelp(true)
        rule.setContent { ProvideAppPalette { UpSheetHost(core) } }
        core.sheetFlow.value = Core.SheetRequest(Payload(F2, "Brass compass on shelf B2."), CompletableDeferred<Decision>())
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("up-send").fetchSemanticsNodes().isNotEmpty() }
        CaptureKit.save(rule, "er-normal-size-sheet-buttons")
        val send = rule.onNodeWithTag("up-send").fetchSemanticsNode().boundsInRoot
        val notNow = rule.onNodeWithTag("up-not-now").fetchSemanticsNode().boundsInRoot
        assertEquals("one row", send.top, notNow.top, 0.5f)
        assertEquals("same width", dp(send.width), dp(notNow.width), 0.6f)
    }
}
