package com.midknightltd.exhibitrelay.ui

import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertTrue

/**
 * A 320 x 568 dp phone at a true 200% text size, with its status and navigation bars, the model download bar and the
 * keyboard up (260 dp from the bottom), on the screens of a tab that have a text field: each field with focus shows whole
 * above the keyboard, the page keeps a quarter of the screen, and the main button can be brought above the keyboard.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h568dp-xxhdpi")
class KeyboardTabsTest(private val name: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> = listOf("register", "register-review", "places", "history", "workspace", "delete-typed")
            .map { arrayOf<Any>(it) }
    }

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() { TestShared.install(); RuntimeEnvironment.setFontScale(2f); LinearFont.on(2f) }
    @After fun tearDown() { LinearFont.off(); scope.cancel() }

    private val keyboardTop = 568f - 260f

    /** The phone's bars and the keyboard, as Android reports them (the keyboard covers the navigation bar). */
    private fun insets(keyboard: Boolean) {
        val d = rule.density.density
        rule.runOnUiThread {
            val b = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * d).toInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (48 * d).toInt()))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, if (keyboard) (260 * d).toInt() else 0))
                .setVisible(WindowInsetsCompat.Type.ime(), keyboard)
                .build()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById<ViewGroup>(android.R.id.content), b)
        }
        rule.waitForIdle()
    }

    private fun window() = rule.onAllNodes(isRoot()).onFirst()

    /** Why an element does not show whole between the status bar and the keyboard; null when it does. */
    private fun hidden(n: SemanticsNode): String? {
        val d = rule.density.density
        val b = n.boundsInRoot
        val tall = n.size.height / d > keyboardTop - 24f
        val whole = (if (tall) b.height / d >= 568f / 4f else b.height + 1f >= n.size.height) && b.width + 1f >= n.size.width
        return if (whole && b.top / d >= 23.5f && b.bottom / d <= keyboardTop + 0.5f) null
        else "shows ${(b.height / d).toInt()} of ${(n.size.height / d).toInt()} dp, from ${(b.top / d).toInt()} to ${(b.bottom / d).toInt()} (keyboard at ${keyboardTop.toInt()})"
    }

    private fun label(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: "field"

    private fun tap(tag: String) {
        rule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test fun fieldsShowAboveTheKeyboardAndThePageKeepsRoom() {
        val core = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.DOWNLOADING),
            world = FakeWorld(deviceAvailable = false, online = false), online = false).core
        runBlocking { core.start(); core.gate.refresh() }
        Seed.workspace(core)
        core.seedBoardRecord("2026.14.3", "Brass ship compass", "Brass fittings and a glass face")
        val start: Screen = when (name) {
            "register" -> Screen.Register()
            "register-review" -> Screen.Register(true)
            "places" -> Screen.Places()
            "history" -> Screen.History
            else -> Screen.Main(MainTab.More)
        }
        rule.setContent { ExhibitRelayApp(core, start) }
        rule.waitForIdle()
        insets(false)
        when (name) {
            "workspace" -> tap("more-workspace")
            "delete-typed" -> { tap("more-delete"); tap("more-delete-next") }
            "places" -> {
                rule.onNode(hasText(S("locations.add_place")) and hasClickAction()).performScrollTo().performClick()
                rule.waitForIdle()
            }
        }
        val count = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size
        assertTrue(count > 0, "$name: no text field")
        val bad = mutableListOf<String>()
        for (i in 0 until count) {
            insets(false)
            val field = rule.onAllNodes(hasSetTextAction())[i]
            runCatching { field.performScrollTo() }
            field.performClick()
            rule.waitForIdle()
            insets(true)
            // A phone brings the field with focus into view.
            runCatching { field.performScrollTo() }
            rule.waitForIdle()
            val n = field.fetchSemanticsNode()
            hidden(n)?.let { bad += "field ${i + 1} \"${label(n)}\" $it" }
            if (i == 0) {
                File("build/keyboard-tabs").mkdirs()
                val bmp = window().captureToImage().asAndroidBitmap()
                File("build/keyboard-tabs/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        insets(true)
        val pages = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot.height / rule.density.density }
        if (pages.isEmpty() || pages.any { it < 568f / 4f }) bad += "the page over the keyboard is ${pages.map { it.toInt() }} dp of 568"
        val main = when (name) {
            "workspace", "places" -> hasText(S("common.save")) and hasClickAction()
            "delete-typed" -> hasTestTag("more-delete-go")
            else -> null
        }
        if (main != null) {
            val button = rule.onAllNodes(main).onLast()
            runCatching { button.performScrollTo() }
            rule.waitForIdle()
            hidden(button.fetchSemanticsNode())?.let { bad += "main button $it" }
        }
        File("build/keyboard-tabs/$name.txt").writeText("$name fields $count pages ${pages.map { it.toInt() }}\n" + bad.joinToString("\n"))
        assertTrue(bad.isEmpty(), "$name:\n" + bad.joinToString("\n"))
    }
}
