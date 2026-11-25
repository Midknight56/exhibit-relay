package com.midknightltd.exhibitrelay.ui

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A 320 x 568 dp phone at 200% text with a keyboard over the lower 42% of the window: on Duplicates, the new number field
 * with focus shows whole above the keyboard, and so does Save.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h568dp-xxhdpi", fontScale = 2f)
class KeyboardRoomTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() {
        TestShared.install()
        LinearFont.on(2f)
    }

    @After fun tearDown() {
        LinearFont.off()
        scope.cancel()
    }

    /** The window of the app. A cursor handle in a field adds a second, tiny one. */
    private fun mainWindow() = rule.onAllNodes(isRoot()).onFirst()

    /** A keyboard as Android reports it: an ime inset over the bottom of the window. Returns the top of the keyboard. */
    private fun keyboard(statusDp: Int = 0): Float {
        val high = mainWindow().fetchSemanticsNode().size.height
        val px = (high * 0.42f).toInt()
        rule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (statusDp * rule.density.density).toInt(), 0, 0))
                .build()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById<ViewGroup>(android.R.id.content), insets)
        }
        rule.waitForIdle()
        return (high - px).toFloat()
    }

    private fun picture(file: String) {
        val bmp = mainWindow().captureToImage().asAndroidBitmap()
        File(CaptureKit.dir, "$file.png").apply { parentFile?.mkdirs() }.outputStream()
            .use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    // The harness itself: a box that keeps its child above the keyboard must see the keyboard.
    @Test fun theTestKeyboardReachesTheLayout() {
        rule.setContent { Box(Modifier.fillMaxSize().imePadding()) { Box(Modifier.align(Alignment.BottomCenter).size(10.dp).testTag("probe")) } }
        rule.waitForIdle()
        val top = keyboard()
        assertTrue(rule.onNodeWithTag("probe").fetchSemanticsNode().boundsInRoot.bottom <= top + 1f)
    }

    @Test fun theNewNumberFieldAndSaveStayAboveTheKeyboard() = newNumber(downloading = false)

    // The tallest top there is: the phone's status bar and the model download bar under the header.
    @Test fun theyStillDoWithTheStatusBarAndTheModelDownloadBar() = newNumber(downloading = true)

    private fun newNumber(downloading: Boolean) {
        val core = DebugWorld(scope, device = FakeDeviceControl(if (downloading) DeviceStatus.DOWNLOADING else DeviceStatus.UNAVAILABLE),
            world = FakeWorld(deviceAvailable = false, online = false), online = false).core
        runBlocking { core.start(); if (downloading) core.gate.refresh() }
        Seed.workspace(core)
        core.seedBoardRecord("2026.14.3", "Brass ship compass")
        core.seedBoardRecord("2026-014-03", "Compass in a wooden box")
        rule.setContent { ExhibitRelayApp(core, Screen.Duplicates) }
        rule.onNode(hasText(S("duplicates.renumber")) and hasClickAction()).performScrollTo().performClick()
        rule.waitForIdle()
        val field = rule.onNode(hasSetTextAction() and hasContentDescription(S("duplicates.new_number")))
        field.performScrollTo().performClick()
        field.performTextReplacement("2026.14.4")
        val top = keyboard(if (downloading) 24 else 0)
        // A phone brings the field with focus into view.
        field.performScrollTo()
        rule.waitForIdle()
        picture(if (downloading) "er-keyboard-duplicates-downloading" else "er-keyboard-duplicates")
        rule.onAllNodesWithTag("model-bar", useUnmergedTree = true).assertCountEquals(if (downloading) 1 else 0)
        val dp = rule.density.density
        val node = field.fetchSemanticsNode()
        val seen = node.boundsInRoot
        val save = rule.onNode(hasText(S("common.save")) and hasClickAction()).fetchSemanticsNode()
        val words = "field shows ${seen.height / dp} of ${node.size.height / dp} dp, ${seen.top / dp} to ${seen.bottom / dp}; " +
            "Save ${save.boundsInRoot.top / dp} to ${save.boundsInRoot.bottom / dp} (${save.boundsInRoot.height / dp} dp); keyboard top ${top / dp}"
        println(words)
        assertTrue("the field is whole: $words", seen.height >= node.size.height - 1f)
        assertTrue("the field is above the keyboard: $words", seen.bottom <= top + 1f)
        assertTrue("Save is whole: $words", save.boundsInRoot.height >= save.size.height - 1f && save.boundsInRoot.height / dp >= 44f)
        assertTrue("Save is above the keyboard: $words", save.boundsInRoot.bottom <= top + 1f)
        assertTrue("Save does not cover the field: $words", seen.bottom <= save.boundsInRoot.top + 1f)
    }
}
