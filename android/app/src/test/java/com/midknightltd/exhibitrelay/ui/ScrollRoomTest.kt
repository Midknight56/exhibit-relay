package com.midknightltd.exhibitrelay.ui

import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.midknightltd.exhibitrelay.data.saveCard
import com.midknightltd.exhibitrelay.data.setTourDone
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A 320 x 568 dp phone at a true 200% text size, with its status and navigation bars: every area that scrolls up and down
 * is at least a quarter of the screen high, so its rows can be reached. Checked with the plain header and with the model
 * download bar under it (the tallest top there is).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h568dp-xxhdpi")
class ScrollRoomTest(private val screen: String, private val state: String) {
    companion object {
        private val names = listOf("tour", "setup", "home", "more", "model", "ledger", "about", "what-goes-up", "capture",
            "review-list", "review-card", "record", "record-new", "source", "duplicates", "duplicates-renumber", "places",
            "unknowns", "register", "register-review", "import", "history")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun cases(): List<Array<Any>> = names.flatMap { n -> listOf("plain", "downloading").map { arrayOf<Any>(n, it) } }
    }

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() { TestShared.install(); RuntimeEnvironment.setFontScale(2f); LinearFont.on(2f) }
    @After fun tearDown() { LinearFont.off(); scope.cancel() }

    /** The phone's own bars: 24 dp above, 48 dp below (three button navigation). */
    private fun phoneBars() {
        val d = rule.density.density
        rule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, (24 * d).toInt(), 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (48 * d).toInt()))
                .build()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById<ViewGroup>(android.R.id.content), insets)
        }
        rule.waitForIdle()
    }

    @Test fun everyScrollingAreaHasAQuarterOfTheScreen() {
        val download = state == "downloading"
        val core = DebugWorld(scope, device = FakeDeviceControl(if (download) DeviceStatus.DOWNLOADING else DeviceStatus.UNAVAILABLE),
            world = FakeWorld(deviceAvailable = false, online = false), online = false).core
        runBlocking { core.start(); if (download) core.gate.refresh() }
        var record = ""
        var card = ""
        if (screen == "setup") core.setTourDone(true)
        if (screen != "tour" && screen != "setup") {
            Seed.workspace(core)
            record = core.seedBoardRecord("2026.14.3", "Brass ship compass", "Brass fittings and a glass face")
            core.seedBoardRecord("2026-014-03", "Compass in a wooden box")
            card = checkNotNull(core.saveCard(JudgeWalkTest.FIRST)).id
        }
        val start: Screen? = when (screen) {
            "tour", "setup" -> null
            "home" -> Screen.Main(MainTab.Home)
            "more" -> Screen.Main(MainTab.More)
            "model" -> Screen.GateScreen
            "ledger" -> Screen.LedgerScreen
            "about" -> Screen.AboutScreen
            "what-goes-up" -> Screen.WhatGoesUpScreen(false)
            "capture" -> Screen.Capture
            "review-list" -> Screen.Review()
            "review-card" -> Screen.Review(card)
            "record" -> Screen.ObjectDetail(record)
            "record-new" -> Screen.ObjectDetail()
            "source" -> Screen.Source(record)
            "duplicates", "duplicates-renumber" -> Screen.Duplicates
            "places" -> Screen.Places()
            "unknowns" -> Screen.Unknowns
            "register" -> Screen.Register()
            "register-review" -> Screen.Register(true)
            "import" -> Screen.Import
            else -> Screen.History
        }
        rule.setContent { if (start == null) ExhibitRelayApp(core) else ExhibitRelayApp(core, start) }
        rule.waitForIdle()
        phoneBars()
        if (screen == "duplicates-renumber") {
            rule.onNode(hasText(S("duplicates.renumber")) and hasClickAction()).performScrollTo().performClick()
            rule.waitForIdle()
        }
        val d = rule.density.density
        val areas = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot.height / d }
        val bar = rule.onAllNodesWithTag("model-bar", useUnmergedTree = true).fetchSemanticsNodes().size
        File("build/room").mkdirs()
        File("build/room/$screen-$state.txt").writeText("$screen $state bar=$bar areas=${areas.map { it.toInt() }}")
        val picture = rule.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        File("build/room/$screen-$state.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("$screen: no area that scrolls", areas.isNotEmpty())
        assertTrue("$screen ($state, download bar $bar): scrolling areas of ${areas.map { it.toInt() }} dp on a 568 dp screen",
            areas.all { it >= 568f / 4f })
    }
}
