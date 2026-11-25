package com.midknightltd.exhibitrelay.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width
import com.midknightltd.exhibitrelay.data.F2
import com.midknightltd.exhibitrelay.data.F4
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
 * A title never breaks inside a word. Every screen of the judge walk opens at 320 dp with the largest font size
 * (font scale 2.0, Android's top setting). Each large text (22 sp and up: the screen titles and card titles) is
 * checked line by line: a line that ends in the middle of a word is a fault. (The web twin is er-title-words.spec.ts.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h568dp-xxhdpi")
class TitleWordsTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val walk = AndroidJudgeWalk(rule, "zz-unused")
    private var largeSeen = 0

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() { scope.cancel(); walk.stop() }

    /** Words that a text layout broke inside: "Duplicat|es". Large texts only. */
    private fun midWordBreaks(): List<String> {
        val out = mutableListOf<String>()
        for (node in rule.onAllNodes(SemanticsMatcher("has text layout") { it.config.contains(SemanticsActions.GetTextLayoutResult) }, useUnmergedTree = true).fetchSemanticsNodes()) {
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val layout = results.firstOrNull() ?: continue
            if (layout.layoutInput.style.fontSize.value < 22f) continue
            largeSeen++
            val text = layout.layoutInput.text.text
            for (line in 0 until layout.lineCount - 1) {
                val end = layout.getLineEnd(line, visibleEnd = false)
                if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) {
                    out += text.substring(maxOf(0, end - 8), end) + "|" + text.substring(end, minOf(text.length, end + 8))
                }
            }
        }
        return out
    }

    @Test @Config(qualifiers = "w120dp-h568dp-xxhdpi") fun theCheckSeesAWordBrokenInTheMiddle() {
        rule.setContent { Text("Duplicates", fontSize = 40.sp, modifier = Modifier.width(120.dp)) }
        assertTrue("a 40 sp word in 120 dp must break: ${midWordBreaks()}", midWordBreaks().isNotEmpty())
    }

    @Test fun noTitleBreaksInsideAWordOnAnyScreenAtFontScale2() = with(walk) {
        val core = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(online = true, deviceAvailable = true), online = true, answers = listOf(
                FakeAnswer(F2, match = "Brass ship compass", text = JudgeWalkTest.fields("2026.14.3", "Brass ship compass", "2026-11-20" to "20 November 2026", "Shelf B2", donor = true)),
                FakeAnswer(F2, match = "Compass in a wooden box", text = JudgeWalkTest.fields("2026-014-03", "Compass in a wooden box", null, "Shelf B2", donor = false)),
                FakeAnswer(F4, text = """{"draft":"The compass is made of brass."}"""),
            )).core
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 2f)) { ExhibitRelayApp(core) }
        }
        val faults = mutableListOf<String>()
        var screens = 0
        fun check() { rule.waitForIdle(); screens++; faults += midWordBreaks() }
        see("From a box to a register."); check()
        tour()
        see(S("register_setup.title")); fill(S("register_setup.workspace_name"), "Harbour museum"); check()
        press(S("register_setup.start")); see(S("home.title")); check()
        press(S("workspace.add_cards")); press(S("capture.type")); fill(S("capture.card_text"), JudgeWalkTest.FIRST); check()
        press(S("capture.save")); see(S("card_review.title"))
        press(S("card_review.mark_donor_line")); press(JudgeWalkTest.DONOR)
        press(S("up.feature_f2_fields")); see(S("card_review.proposal")); check()
        press(S("card_review.approve_card")); see(S("object.title")); check()
        press(S("object.view_source")); see(S("source.title")); check()
        home()
        typeCard(JudgeWalkTest.SECOND); press(S("up.feature_f2_fields")); see(S("card_review.proposal"))
        press(S("card_review.approve_card")); see(S("object.title")); home()
        press(S("workspace.duplicates_to_check"), substring = true); see(S("duplicates.near")); check()
        press(S("duplicates.renumber")); pick(S("history.record"), "Compass in a wooden box"); fill(S("duplicates.new_number"), "2026.14.4")
        press(S("common.save")); see(S("duplicates.empty")); home()
        press(S("locations.title")); press(S("locations.add_place")); fill(S("locations.place_name"), "Shelf B2"); press(S("common.save"))
        see(S("locations.tree")); pick(S("object.title"), "Brass ship compass"); pick(S("locations.move_to"), "Shelf B2"); check()
        home()
        press(S("workspace.unknowns"), substring = true); see("Compass in a wooden box"); check(); home()
        press(S("register.title")); see("2026.14.4"); check()
        press(S("import.title")); see(S("import.title")); check(); home()
        press(S("history.title")); see(S("history.title")); check(); home()
        press(S("tab.more")); see(S("more.cloud")); check()
        press(S("more.model")); check(); home(); press(S("tab.more"))
        press(S("more.ledger")); check(); home(); press(S("tab.more"))
        press("What goes up"); check(); home(); press(S("tab.more"))
        press(S("more.about")); check()
        assertTrue("walked $screens screens", screens >= 18)
        assertTrue("only $largeSeen large texts were checked: the titles must be among them", largeSeen >= 18)
        assertEquals("words broken inside, on ${screens} screens: ${faults.distinct()}", 0, faults.distinct().size)
    }
}
