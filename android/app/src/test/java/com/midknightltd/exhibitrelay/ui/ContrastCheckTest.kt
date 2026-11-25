package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.CardFields
import com.midknightltd.exhibitrelay.data.addPlace
import com.midknightltd.exhibitrelay.data.confirmCard
import com.midknightltd.exhibitrelay.data.saveCard
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Drawn text stands out from what is behind it, measured on the pixels (CaptureKit.contrastProblems). A palette test
 * checks only the pairs it lists: an app drew "Ready to send." in a chip's fill colour on a white card (1.05 to 1) and
 * every palette pair still passed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContrastCheckTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    /** The check catches what it is for: pale words on white are named, dark words on white are not. */
    @Test fun aPlantedPaleTextIsNamed() {
        rule.setContent {
            Column(Modifier.background(Color.White)) {
                Text("Pale words", color = Color(0xFFCDEFE6))
                Text("Dark words", color = Color(0xFF0B2233))
                Text("Gone words", color = Color.White)
                Text("!", color = Color(0xFF0B2233))
            }
        }
        val named = CaptureKit.contrastProblems(rule)
        assertTrue(named.size == 2 && "Pale words" in named[0] && "Gone words" in named[1],
            "the pale and the white on white words are named, the dark words and the dark \"!\" are not: $named")
    }

    /** A box in its own window is measured on its own picture, found as the screen walk finds it (by its window's root). */
    @Test fun aPlantedPaleTextInABoxIsNamed() {
        rule.setContent {
            Column(Modifier.background(Color.White)) {
                Text("Page words", color = Color(0xFF0B2233))
                androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
                    Column(Modifier.background(Color.White).padding(16.dp)) {
                        Text("Pale in box", color = Color(0xFFCDEFE6))
                        Text("Dark in box", color = Color(0xFF0B2233))
                    }
                }
            }
        }
        rule.waitForIdle()
        var top = rule.onNode(androidx.compose.ui.test.isDialog()).fetchSemanticsNode()
        while (top.parent != null) top = top.parent!!
        val window = androidx.compose.ui.test.SemanticsMatcher("the box's window") { it.id == top.id }
        val named = CaptureKit.contrastProblems(rule, window)
        assertTrue(named.size == 1 && "Pale in box" in named[0], "only the pale words in the box are named: $named")
    }

    /** A chip's fill used as words on the screen's ground is named (the trap Palette.success set when it was a fill). */
    @Test fun aChipFillUsedAsWordsIsNamed() {
        rule.setContent {
            ProvideAppPalette {
                Column(Modifier.background(Tokens.p.surface).padding(16.dp)) { Text("Ready to send.", color = Tokens.p.deviceChip) }
            }
        }
        val p = Palette.default
        val ratio = com.midknightltd.hybridkit.a11y.Contrast.ratio(p.deviceChip.toArgb(), p.surface.toArgb())
        // Only a pale fill is a trap; a palette whose chip fill reads as words passes either way.
        if (ratio < 4.5) assertTrue(CaptureKit.contrastProblems(rule).any { "Ready to send." in it }, "fill at $ratio to 1 was not named")
    }

    private fun parts() {
        rule.setContent {
            ProvideAppPalette {
                Column(Modifier.background(Tokens.p.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (kind in ChipKind.entries) ChipView("Chip ${kind.name}", kind)
                    for (kind in ActionKind.entries) ActionButton("Button ${kind.name}", onClick = {}, kind = kind)
                    QuietButton("Quiet button", onClick = {})
                    WaitCard("Reading", "One moment")
                    ErrorLine("Could not save.")
                    SectionTitle("Section")
                    CardBox { Text("Card words", color = Tokens.p.text) }
                    CardBox(raised = true) { Text("Raised words", color = Tokens.p.secondOnRaised) }
                    Text("Good words", color = Tokens.p.success)
                    Text("Note words", color = Tokens.p.warning)
                }
            }
        }
        rule.waitForIdle()
    }

    @Config(qualifiers = "w390dp-h1400dp-notnight") @Test fun kitPartsReadInLight() {
        parts()
        assertEquals(emptyList(), CaptureKit.contrastProblems(rule))
    }

    @Config(qualifiers = "w390dp-h1400dp-night") @Test fun kitPartsReadInDark() {
        parts()
        assertEquals(emptyList(), CaptureKit.contrastProblems(rule))
    }

    private fun everyScreen(): List<String> {
        val out = mutableListOf<String>()
        val screen = androidx.compose.runtime.mutableStateOf<Screen?>(null)
        val w = DebugWorld(scope)
        runBlocking { w.core.start() }
        Seed.workspace(w.core, "Harbour museum")
        fun record(number: String, name: String): Pair<String, String> {
            val words = "Brass fittings and a glass face"
            val card = checkNotNull(w.core.saveCard("$number\n$name\n$words"))
            val empty = CardField("", "")
            val fields = CardFields(CardField(number, number), CardField(name, name), empty, CardField(words, words), empty)
            return checkNotNull(w.core.confirmCard(card.id, fields)?.linkedObject).id to card.id
        }
        val (objectId, approvedCard) = record("2026.14.3", "Brass ship compass")
        record("2026-014-03", "Compass in a wooden box")
        checkNotNull(w.core.addPlace("Shelf B2"))
        val review = checkNotNull(w.core.saveCard(JudgeWalkTest.FIRST)).id
        val screens = listOf(Screen.Tour, Screen.Setup, Screen.Main(MainTab.Home), Screen.Main(MainTab.More),
            Screen.GateScreen, Screen.WhatGoesUpScreen(), Screen.LedgerScreen, Screen.AboutScreen, Screen.Capture,
            Screen.Review(review), Screen.Review(approvedCard), Screen.ObjectDetail(objectId), Screen.Source(objectId),
            Screen.Places(objectId), Screen.Register(), Screen.Register(true), Screen.Duplicates, Screen.Unknowns,
            Screen.Import, Screen.History)
        rule.setContent { screen.value?.let { s -> androidx.compose.runtime.key(s) { ExhibitRelayApp(w.core, s) } } }
        for (s in screens) {
            rule.runOnIdle { screen.value = s }
            rule.waitForIdle()
            out += CaptureKit.contrastProblems(rule).map { "$s: $it" }
        }
        return out
    }

    @Config(qualifiers = "w390dp-h2400dp-notnight-xhdpi") @Test fun everyScreenReadsInLight() = assertEquals(emptyList(), everyScreen())
    @Config(qualifiers = "w390dp-h2400dp-night-xhdpi") @Test fun everyScreenReadsInDark() = assertEquals(emptyList(), everyScreen())
}
