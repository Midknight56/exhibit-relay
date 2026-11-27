package com.midknightltd.exhibitrelay.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The Android walk in docs/JUDGES.md, pressed button by button, with one phone picture per step (docs/judge-walk/android). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp-xxhdpi")
class JudgeWalkTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var walk: AndroidJudgeWalk

    @Before fun setUp() {
        TestShared.install()
        walk = AndroidJudgeWalk(rule, "android")
    }

    @After fun tearDown() = walk.stop()

    @Test fun twoCardsANearSameNumberADraftAShelfAndTheRegister() = with(walk) {
        start(device = DeviceStatus.AVAILABLE, online = true, answers = listOf(
            FakeAnswer(F2, match = "Brass ship compass", text = fields("2026.14.3", "Brass ship compass", "2026-11-20" to "20 November 2026", "Shelf B2", donor = true)),
            FakeAnswer(F2, match = "Compass in a wooden box", text = fields("2026-014-03", "Compass in a wooden box", null, "Shelf B2", donor = false)),
            FakeAnswer(F4, text = """{"draft":"The compass is made of brass."}"""),
        ))
        step(1, "tour") {
            see("From a box to a register.")
        }
        tour()
        step(2, "setup") {
            see(S("register_setup.title"))
            fill(S("register_setup.workspace_name"), "Harbour museum")
        }
        press(S("register_setup.start"))
        see(S("home.title"))

        step(3, "type the first card") { typeCard(FIRST) }
        step(4, "mark the donor line") {
            press(S("card_review.mark_donor_line"))
            press(DONOR)
        }
        step(5, "find the fields") {
            press(S("up.feature_f2_fields"))
            see(S("card_review.proposal"))
            see("20 November 2026")
        }
        press(S("card_review.approve_card"))
        step(6, "object record") {
            see(S("object.title"))
            see("Brass ship compass")
        }
        press(S("object.view_source"))
        see(S("source.title"))
        home()

        step(7, "second card") {
            typeCard(SECOND)
            press(S("up.feature_f2_fields"))
            see(S("card_review.proposal"))
        }
        press(S("card_review.approve_card"))
        see(S("object.title"))
        home()

        step(8, "duplicates") {
            rule.onNode(hasText(S("workspace.duplicates_to_check"), substring = true) and hasClickAction())
                .assert(hasText(S("workspace.tile_count", "count" to 1))).performClick()
            rule.onNodeWithText(S("duplicates.empty")).assertDoesNotExist()
            rule.onNodeWithText(S("duplicates.near")).assertExists()
            rule.onNodeWithText("2026.14.3", substring = true).assertExists()
            rule.onNodeWithText("2026-014-03", substring = true).assertExists()
            press(S("duplicates.renumber"))
            pick(S("history.record"), "Compass in a wooden box")
            fill(S("duplicates.new_number"), "2026.14.4")
        }
        press(S("common.save"))
        see(S("duplicates.empty"))
        home()

        step(9, "draft description") {
            press(S("register.title"))
            pressRow("2026.14.3")
            see("Brass ship compass")
            press(S("object.draft_description"))
            closeAskIfShown()
            see("The compass is made of brass.")
        }
        press(S("object.approve"))
        home()

        step(10, "shelf") {
            press(S("locations.title"))
            press(S("locations.add_place"))
            fill(S("locations.place_name"), "Shelf B2")
            press(S("common.save"))
            see(S("locations.tree"))
            for (name in listOf("Brass ship compass", "Compass in a wooden box")) {
                pick(S("object.title"), name)
                pick(S("locations.move_to"), "Shelf B2")
                // The Move under Move to (the place tree has its own Move buttons above it).
                rule.onAllNodes(hasText(S("locations.move")) and hasClickAction() and isEnabled()).onLast()
                    .also { runCatching { it.performScrollTo() } }.performClick()
                rule.waitForIdle()
            }
            see(S("locations.tree"))
        }
        home()
        step(11, "unknowns") {
            press(S("workspace.unknowns"), substring = true)
            see("Compass in a wooden box")
        }
        home()
        step(12, "register") {
            press(S("register.title"))
            see(S("register.export_csv"))
            see("2026.14.4")
        }
        home()
        step(13, "history") {
            press(S("history.title"))
            see(S("history.title"))
        }
        home()
        step(14, "more") {
            press(S("tab.more"))
            see(S("more.cloud"))
        }
    }

    companion object {
        const val FIRST = "2026.14.3\nBrass ship compass\nReceived 20 November 2026\nGiven by Ada Moreau\nShelf B2"
        const val SECOND = "2026-014-03\nCompass in a wooden box\nShelf B2"
        const val DONOR = "Given by Ada Moreau"

        fun fields(number: String, name: String, date: Pair<String, String>?, place: String, donor: Boolean) = buildJsonObject {
            fun field(key: String, value: String, quote: String = value) = putJsonObject(key) { put("value", value); put("quote", quote) }
            field("number", number)
            field("object_name", name)
            if (date != null) field("date_received", date.first, date.second) else field("date_received", "")
            field("description", "")
            field("location_note", place)
            put("donor_present", donor)
        }.toString()
    }
}

internal class AndroidJudgeWalk(val rule: ComposeContentTestRule, private val folder: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val out = File(System.getProperty("user.dir"), "../../docs/judge-walk/$folder").canonicalFile

    fun stop() = scope.cancel()

    fun start(device: DeviceStatus, online: Boolean, answers: List<FakeAnswer> = emptyList()) {
        val core = DebugWorld(scope, device = FakeDeviceControl(device),
            world = FakeWorld(online = online, deviceAvailable = device == DeviceStatus.AVAILABLE),
            answers = answers, online = online).core
        rule.setContent { ExhibitRelayApp(core) }
    }

    fun tour() {
        press(S("common.next"))
        press(S("common.next"))
        press(S("common.start"))
    }

    fun step(n: Int, name: String, action: () -> Unit) {
        try { action() } catch (failure: Throwable) {
            throw AssertionError("step $n ($name): ${failure.message}\n${rule.onRoot().printToString()}", failure)
        }
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        out.mkdirs()
        File(out, "step-$n.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(node: SemanticsMatcher) {
        rule.waitUntil(node.description, 20_000) { rule.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }

    fun press(text: String, substring: Boolean = false) {
        val node = hasText(text, substring = substring) and hasClickAction() and isEnabled()
        waitFor(node)
        val control = rule.onAllNodes(node).onFirst()
        runCatching { control.performScrollTo() }
        control.performClick()
        rule.waitForIdle()
    }

    fun see(text: String) {
        val words = hasText(text, substring = true, ignoreCase = true)
        waitFor(words)
        runCatching { rule.onAllNodes(words).onFirst().performScrollTo() }
    }

    fun fill(label: String, value: String) {
        val field = hasSetTextAction() and hasContentDescription(label)
        waitFor(field)
        val input = rule.onAllNodes(field).onFirst()
        runCatching { input.performScrollTo() }
        input.performTextReplacement(value)
        rule.waitForIdle()
    }

    /** Presses the register row whose tag carries [number] (the whole ruled row opens the record). */
    fun pressRow(number: String) {
        val row = androidx.compose.ui.test.hasTestTag("ledger-row") and hasText(number, substring = true)
        waitFor(row)
        val node = rule.onAllNodes(row)[0]
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    /** A picker shows its current choice on a button right under its title; the dialog lists the choices. */
    fun pick(title: String, choice: String) {
        val nodes = hasText(title) or hasClickAction()
        waitFor(hasText(title) and !hasClickAction())
        val found = rule.onAllNodes(nodes).fetchSemanticsNodes()
        val label = found.indexOfFirst { n ->
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { it.text == title } == true &&
                androidx.compose.ui.semantics.SemanticsActions.OnClick !in n.config
        }
        check(label >= 0) { "no picker titled $title" }
        val picker = rule.onAllNodes(nodes)[label + 1]
        runCatching { picker.performScrollTo() }
        picker.performClick()
        rule.waitForIdle()
        // The choice inside the dialog: a tag row behind it can carry the same name.
        val inDialog = hasText(choice, substring = true) and hasClickAction() and
            androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog())
        waitFor(inDialog)
        rule.onAllNodes(inDialog)[0].performClick()
        rule.waitForIdle()
    }

    fun typeCard(text: String) {
        press(S("workspace.add_cards"))
        press(S("capture.type"))
        fill(S("capture.card_text"), text)
        press(S("capture.save"))
        see(S("card_review.title"))
    }

    fun closeAskIfShown() {
        rule.waitForIdle()
        val notNow = hasText(S("up.not_now")) and hasClickAction()
        if (rule.onAllNodes(notNow).fetchSemanticsNodes().isNotEmpty()) rule.onAllNodes(notNow).onFirst().performClick()
    }

    fun home() {
        val tab = hasText(S("tab.home")) and hasClickAction()
        if (rule.onAllNodes(tab).fetchSemanticsNodes().isEmpty()) rule.onAllNodes(hasText(S("common.back")) and hasClickAction()).onFirst().performClick()
        press(S("tab.home"))
    }
}
