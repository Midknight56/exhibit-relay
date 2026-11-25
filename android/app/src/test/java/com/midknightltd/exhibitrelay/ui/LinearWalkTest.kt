package com.midknightltd.exhibitrelay.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.F1
import com.midknightltd.exhibitrelay.data.F2
import com.midknightltd.exhibitrelay.data.LinkView
import com.midknightltd.exhibitrelay.data.OtherWorkspace
import com.midknightltd.exhibitrelay.data.addPlace
import com.midknightltd.exhibitrelay.data.answerEligibility
import com.midknightltd.exhibitrelay.data.approveObject
import com.midknightltd.exhibitrelay.data.confirmCard
import com.midknightltd.exhibitrelay.data.copyArchive
import com.midknightltd.exhibitrelay.data.moveRegisterObject
import com.midknightltd.exhibitrelay.data.olderWorkspaces
import com.midknightltd.exhibitrelay.data.renameWorkspace
import com.midknightltd.exhibitrelay.data.saveCard
import com.midknightltd.exhibitrelay.data.setCloudHelp
import com.midknightltd.exhibitrelay.data.setSync
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.CardFields
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.gate.DeviceStatus
import com.midknightltd.hybridkit.preview.Attachment
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.preview.Payload
import com.midknightltd.hybridkit.queue.CloudJob
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Walk each screen at 320 dp with every text size doubled and real font measurement. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h640dp-xxhdpi", fontScale = 2f)
class LinearWalkTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val routes = mutableStateOf<Pair<String, Screen>?>(null)
    private val findings = linkedSetOf<String>()
    private val sendSample = Payload(F2, "Brass compass in a wooden box\nShelf B2")
    private lateinit var core: Core

    @Test fun lightWalk() = walk { allScreens() }

    // The smallest phone height: the header and a pinned step must still leave room to scroll.
    @Config(qualifiers = "w320dp-h568dp-xxhdpi", fontScale = 2f)
    @Test fun smallPhoneWalk() = walk { allScreens() }

    private fun CoroutineScope.allScreens() {
        mount(DebugWorld(this, signedIn = true, device = FakeDeviceControl(DeviceStatus.UNAVAILABLE)).core)

        visit("tour-1", Screen.Tour)
        checkScreen("tour-2") { press(S("common.next")) }
        checkScreen("tour-3") { press(S("common.next")) }
        checkScreen("setup") {
            press(S("common.start"))
            rule.onNodeWithText(S("register_setup.title")).assertExists()
        }
        visit("setup-numbering", Screen.Setup) {
            press(S("register_setup.numbering_pattern"))
        }
        Seed.workspace(core, "Harbour museum")
        val (review, record, approvedCard) = seedRecords()

        visit("home", Screen.Main())
        visit("add-cards", Screen.Main()) { press(S("workspace.add_cards")) }
        visit("add-cards-type", Screen.Capture) {
            press(S("capture.type"))
            rule.onNode(hasSetTextAction() and hasContentDescription(S("capture.card_text")))
                .performTextReplacement(JudgeWalkTest.FIRST)
        }
        visit("review-list", Screen.Review())
        visit("review-card", Screen.Review(review))
        visit("review-approved", Screen.Review(approvedCard))
        visit("review-mark-donor", Screen.Review(review)) {
            press(S("card_review.mark_donor_line"))
            revealText(JudgeWalkTest.DONOR)
        }
        visit("review-edit-transcript", Screen.Review(review)) {
            press(S("card_review.edit"))
            revealField(S("card_review.transcript"))
        }
        visit("record", Screen.ObjectDetail(record))
        visit("record-new", Screen.ObjectDetail())
        visit("record-link-card", Screen.ObjectDetail(record)) { press(S("object.link_card")) }
        visit("source", Screen.Source(record))
        visit("register", Screen.Main()) { press(S("register.title")) }
        visit("register-in-review", Screen.Register(reviewOnly = true))
        visit("import", Screen.Register()) { press(S("import.title")) }
        checkScreen("import-columns") { chooseCsv() }
        checkScreen("import-preview") { press(S("import.preview")) }
        for (column in listOf("number", "name", "description", "place")) {
            checkScreen("dialog-import-$column", dialog = true, closeDialog = true) { openPicker(S("csv.column.$column")) }
        }
        visit("locations", Screen.Places())
        visit("locations-move", Screen.Places(record))
        visit("locations-add", Screen.Places()) { press(S("locations.add_place")); revealField(S("locations.place_name")) }
        visit("dialog-location-parent", Screen.Places(), dialog = true) {
            press(S("locations.add_place"))
            openPicker(S("locations.parent_place"))
        }
        visit("dialog-location-record", Screen.Places(), dialog = true) {
            openPicker(S("object.title"))
        }
        visit("dialog-location-move", Screen.Places(record), dialog = true) {
            openPicker(S("locations.move_to"))
        }
        visit("duplicates", Screen.Duplicates) {
            fun button(key: String) = boardBounds(rule.onAllNodes(hasText(S(key)) and hasClickAction()).onFirst())
            val keep = button("duplicates.keep")
            val merge = button("duplicates.merge")
            val renumber = button("duplicates.renumber")
            assertTrue("Duplicate actions stack at 200% text", keep.bottom < merge.top && merge.bottom < renumber.top)
        }
        visit("duplicates-renumber", Screen.Duplicates) {
            press(S("duplicates.renumber"))
            revealField(S("duplicates.new_number"))
            rule.onNode(hasText(S("common.save")) and hasAnyAncestor(hasTestTag("bottom-action")))
                .assertIsDisplayed().assertIsNotEnabled()
        }
        visit("dialog-duplicate-record", Screen.Duplicates, dialog = true) {
            press(S("duplicates.renumber"))
            openPicker(S("history.record"))
        }
        visit("duplicates-merge", Screen.Duplicates) { press(S("duplicates.merge")); revealText(S("common.keep")) }
        visit("dialog-duplicate-keep", Screen.Duplicates, dialog = true) {
            press(S("duplicates.merge"))
            openPicker(S("common.keep"))
        }
        visit("unknowns", Screen.Unknowns)
        visit("history", Screen.History)

        core.setSync(false)
        val more = Screen.Main(MainTab.More)
        visit("more", more)
        visit("more-sync-confirm", more) { tapTag("more-sync"); reveal("more-sync-yes") }
        visit("more-workspace", more) { tapTag("more-workspace"); revealField(S("setup.name")) }
        visit("more-account", more) { tapTag("more-account"); reveal("more-account-kind") }
        visit("more-copy", more) { tapTag("more-copy"); reveal("more-copy-make") }
        visit("more-restore", more) { tapTag("more-restore"); reveal("more-restore-pick") }
        visit("more-older", more) { tapTag("more-older"); revealText(S("more.copy_none")) }
        visit("more-restore-choice", more) {
            tapTag("more-restore")
            chooseFile("linear-copy.json", hasTestTag("more-restore-ready"),
                write = { file -> file.outputStream().use { core.copyArchive(it) } },
                launch = { tapTag("more-restore-pick") })
            reveal("more-restore-open")
        }
        visit("more-older-choice", more) {
            val older = core.olderWorkspaces().first()
            tapTag("more-older")
            tapTag("more-older-${older.key}")
            reveal("more-older-open")
        }
        visit("more-delete", more) { tapTag("more-delete"); revealText(S("delete.step1")) }
        visit("more-sign-out-confirm", more) {
            tapTag("more-account"); tapTag("more-sign-out"); reveal("more-sign-out-yes")
        }
        visit("more-account-choice", more) {
            core.link.value = LinkView.Clash("account", OtherWorkspace(2, "2026-11-18", "Account workspace"))
            tapTag("more-account"); reveal("more-collision")
        }
        core.link.value = null
        visit("more-delete-confirm", more) {
            tapTag("more-delete"); tapTag("more-delete-next"); reveal("more-delete-type")
        }
        visit("model", Screen.GateScreen)
        visit("ledger", Screen.LedgerScreen)
        runBlocking { core.env.jobStore.put(CloudJob("linear-failed", F2, JobStatus.FAILED, uncertain = true)) }
        visit("ledger-job", Screen.LedgerScreen) { reveal("job-failed") }
        visit("about", Screen.AboutScreen)

        core.setCloudHelp(true)
        visit("cloud-questions", Screen.WhatGoesUpScreen(ask = true))
        openCloud()
        core.whatGoesUp.recordSent(sendSample.copy(text = List(4) { sendSample.text }.joinToString("\n")))
        visit("what-goes-up-model", Screen.WhatGoesUpScreen())
        visit("what-goes-up-sync", Screen.WhatGoesUpScreen()) { press(S("up.tab_sync")) }
        preview("what-goes-up-sheet", Screen.Review(review), sendSample)
        preview("what-goes-up-photo", Screen.Capture,
            Payload(F1, "Card picture", listOf(Attachment("image", 24_000, "Card picture"))))
        conflictSheet(this)
    }

    @Config(qualifiers = "w320dp-h640dp-night-xxhdpi", fontScale = 2f)
    @Test fun darkWalk() = walk {
        mount(DebugWorld(this, device = FakeDeviceControl(DeviceStatus.UNAVAILABLE)).core)
        Seed.workspace(core, "Harbour museum")
        val (review) = seedRecords()
        visit("home-dark", Screen.Main())
        visit("review-card-dark", Screen.Review(review))
        pictureAt("review-card-dark-edit") { revealText(S("card_review.edit")) }
        pictureAt("review-card-dark-approve") { revealText(S("card_review.approve_card")) }
        visit("register-dark", Screen.Register())
        pictureAt("register-dark-number") { revealText("2026-014-03") }
        openCloud()
        preview("what-goes-up-sheet-dark", Screen.Review(review), sendSample, showActions = true)
    }

    private fun conflictSheet(scope: CoroutineScope) {
        val world = DebugWorld(scope, signedIn = true)
        core = world.core
        runBlocking {
            core.start()
            Seed.workspace(core)
            core.syncNow()
            val (path, row) = world.account.written.entries.single()
            world.account.written[path] = JsonObject(row + mapOf(
                "name" to JsonPrimitive("Account workspace"), "revision" to JsonPrimitive(2),
            ))
            core.renameWorkspace("Edited workspace")
            core.syncNow()
        }
        visit("conflict-sheet", Screen.Main()) { rule.onNodeWithTag("conflict-sheet").assertExists() }
    }

    private fun walk(body: CoroutineScope.() -> Unit) {
        TestShared.install()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        try {
            LinearFont.on(2f)
            scope.body()
            assertTrue(findings.joinToString("\n"), findings.isEmpty())
        } finally {
            LinearFont.off()
            scope.cancel()
        }
    }

    private fun mount(world: Core) {
        core = world
        runBlocking { core.start() }
        rule.setContent {
            routes.value?.let { (name, screen) -> key(name) { ExhibitRelayApp(core, screen) } }
        }
    }

    private fun seedRecords(): Triple<String, String, String> {
        fun makeRecord(number: String, name: String): Pair<String, String> {
            val description = "Brass fittings and a glass face"
            val card = checkNotNull(core.saveCard("$number\n$name\n$description"))
            val empty = CardField("", "")
            val fields = CardFields(CardField(number, number), CardField(name, name), empty,
                CardField(description, description), empty)
            return checkNotNull(core.confirmCard(card.id, fields)?.linkedObject).id to card.id
        }
        val (record, approvedCard) = makeRecord("2026.14.3", "Brass ship compass")
        makeRecord("2026-014-03", "Compass in a wooden box")
        val (approvedRecord) = makeRecord("2026.20.2", "Brass telescope")
        check(core.approveObject(approvedRecord))
        val shelf = checkNotNull(core.addPlace("Shelf B2"))
        checkNotNull(core.addPlace("Box 4", shelf.id))
        for (letter in 'C'..'F') checkNotNull(core.addPlace("Shelf ${letter}2"))
        check(core.moveRegisterObject(record, shelf.id) == null)
        val review = checkNotNull(core.saveCard(JudgeWalkTest.FIRST)).id
        return Triple(review, record, approvedCard)
    }

    private fun openCloud() {
        core.answerEligibility(true, "JM")
        core.setCloudHelp(true)
    }

    private fun preview(name: String, screen: Screen, payload: Payload, showActions: Boolean = false) {
        core.whatGoesUp.deny.assertClean(payload)
        val answer = CompletableDeferred<Decision>()
        try {
            visit(name, screen) {
                core.sheetFlow.value = Core.SheetRequest(payload, answer)
                rule.onNodeWithTag("up-payload").assertExists()
            }
            if (showActions) pictureAt("$name-actions") { reveal("up-not-now") }
        } finally {
            core.sheetFlow.value = null
            answer.cancel()
        }
    }

    private fun visit(name: String, screen: Screen, dialog: Boolean = false, prepare: () -> Unit = {}) =
        checkScreen(name, dialog) {
            routes.value = name to screen
            rule.waitForIdle()
            prepare()
        }

    private fun attempt(screen: String, node: String, action: () -> Unit) {
        try {
            action()
        } catch (failure: Exception) {
            report(screen, node, failure.message.orEmpty())
        } catch (failure: AssertionError) {
            report(screen, node, failure.message.orEmpty())
        }
    }

    private fun checkScreen(name: String, dialog: Boolean = false, closeDialog: Boolean = false, prepare: () -> Unit = {}) {
        attempt(name, "screen") {
            prepare()
            rule.waitForIdle()
            val window = if (dialog) {
                val dialogRoot = ancestors(rule.onNode(isDialog()).fetchSemanticsNode()).last().id
                SemanticsMatcher("dialog root") { it.id == dialogRoot }
            } else null
            attempt(name, "picture") {
                if (window == null) CaptureKit.save(rule, "er-linear-$name")
                else CaptureKit.save(rule, "er-linear-$name", window)
            }
            measure(name, window)
        }
        if (closeDialog) attempt(name, "cancel") {
            val cancel = hasText(S("common.cancel")) and hasClickAction() and hasAnyAncestor(isDialog())
            if (rule.onAllNodes(cancel).fetchSemanticsNodes().isNotEmpty()) tap(rule.onNode(cancel))
        }
    }

    private fun pictureAt(name: String, reveal: () -> Unit) = attempt(name, "picture") {
        reveal()
        CaptureKit.save(rule, "er-linear-$name")
    }

    private fun press(text: String) = tap(rule.onAllNodes(hasText(text) and hasClickAction() and isEnabled()).onFirst())
    private fun tapTag(tag: String) = tap(rule.onNodeWithTag(tag, useUnmergedTree = true))
    private fun reveal(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo()
    private fun revealText(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).onLast().performScrollTo()
    private fun revealField(label: String) = rule.onNode(hasSetTextAction() and hasContentDescription(label)).performScrollTo()

    private fun tap(node: SemanticsNodeInteraction) {
        runCatching { node.performScrollTo() }
        node.performClick()
        rule.waitForIdle()
    }

    private fun openPicker(title: String) {
        // The picker button immediately follows its own label in reading order.
        val label = hasText(title) and !hasClickAction()
        val buttonsAndLabel = label or hasTestTag("picker-field")
        val nodes = rule.onAllNodes(buttonsAndLabel)
        val index = nodes.fetchSemanticsNodes().indexOfFirst(label::matches)
        check(index >= 0) { "No picker labelled $title" }
        tap(nodes[index + 1])
    }

    private fun chooseCsv() = chooseFile(
        filename = "linear-register.csv",
        shown = hasText(S("import.column_map")),
        write = { it.writeText("number,name,description,place\n2026.20.1,Brass telescope,Brass tube,Shelf B2\n") },
        launch = { press(S("import.choose_csv")) },
    )

    private fun chooseFile(filename: String, shown: SemanticsMatcher, write: (File) -> Unit, launch: () -> Unit) {
        val activity = rule.activity
        val file = File(activity.cacheDir, filename)
        try {
            write(file)
            launch()
            rule.runOnIdle {
                val shadow = shadowOf(activity)
                val request = checkNotNull(shadow.nextStartedActivityForResult)
                shadow.receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            }
            rule.waitUntil(5_000) { rule.onAllNodes(shown).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            file.delete()
        }
    }

    private fun root(window: SemanticsMatcher?): SemanticsNode =
        (window?.let { rule.onNode(it, useUnmergedTree = true) } ?: rule.onRoot(useUnmergedTree = true))
            .fetchSemanticsNode()

    private fun ancestors(node: SemanticsNode) = generateSequence(node) { it.parent }
    private fun nodes(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + if (node.config.isClearingSemantics) emptyList() else node.children.flatMap(::nodes)

    private fun tag(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.TestTag)
    private fun label(node: SemanticsNode): String =
        tag(node) ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
        ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        ?: "node ${node.id}"

    private fun whole(node: SemanticsNode): Rect =
        Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))

    private fun overlaps(a: Rect, b: Rect, tolerance: Float): Boolean =
        minOf(a.right, b.right) - maxOf(a.left, b.left) > tolerance &&
            minOf(a.bottom, b.bottom) - maxOf(a.top, b.top) > tolerance

    private fun report(screen: String, node: String, problem: String) {
        fun oneLine(text: String) = text.replace(Regex("\\s+"), " ").trim()
        findings += "$screen | ${oneLine(node)} | ${oneLine(problem)}"
    }

    private data class Exposure(val label: String, val height: Float, var shownTo: Float = 0f)

    private fun measure(screen: String, window: SemanticsMatcher?) {
        val density = rule.density.density
        val tolerance = density * 0.5f
        val exposure = mutableMapOf<Int, Exposure>()
        val start = root(window)
        // An area that scrolls must be at least a quarter of the screen tall, or its rows cannot be reached.
        val screenDp = rule.activity.resources.configuration.screenHeightDp
        for (area in nodes(start)) {
            val axis = area.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: continue
            val tall = area.size.height / density
            if (rule.runOnIdle { axis.maxValue() } > 0f && tall < screenDp / 4f) {
                report(screen, "scroll area", "only ${tall.toInt()} dp tall on a $screenDp dp screen")
            }
        }
        val widthDp = if (window == null) 320 else (start.size.width / density).toInt()
        val scroll = nodes(start).firstOrNull {
            it.config.contains(SemanticsProperties.VerticalScrollAxisRange) && it.config.contains(SemanticsActions.ScrollBy)
        }
        val scrollHandle = scroll?.let { scroller ->
            rule.onNode(SemanticsMatcher("vertical scroll area") { it.id == scroller.id }, useUnmergedTree = true)
        }
        val range = scroll?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
        fun scrollBy(distance: Float) {
            scrollHandle?.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, distance) }
            rule.waitForIdle()
        }
        fun position() = rule.runOnIdle { range?.value?.invoke() ?: 0f }
        val initial = position()
        if (initial > 0f) {
            if (scroll?.config?.contains(SemanticsActions.ScrollToIndex) == true) {
                scrollHandle?.performSemanticsAction(SemanticsActions.ScrollToIndex) { it(0) }
                rule.waitForIdle()
            } else scrollBy(-initial)
        }

        var samples = 0
        while (true) {
            val reported = findings.size
            val frame = root(window)
            val tree = nodes(frame)
            val reach = rule.onAllNodes(SemanticsMatcher("reachable node") { true })
                .fetchSemanticsNodes().mapTo(mutableSetOf()) { it.id }
            val helper = CaptureKit.layoutProblems(rule, widthDp, density, window)
            helper.forEach { issue ->
                val split = issue.indexOf(": ")
                if (split > 0) report(screen, issue.take(split), issue.drop(split + 2))
                else report(screen, issue.substringBefore(" overlaps "), issue)
            }
            rule.runOnIdle {
                val pins = tree.filter { tag(it) in setOf("top-bar", "model-bar", "bottom-bar", "bottom-action") }
                val controls = tree.filter { it.id in reach &&
                    (it.config.contains(SemanticsActions.OnClick) || it.config.contains(SemanticsActions.SetText)) }
                val controlIds = controls.mapTo(mutableSetOf()) { it.id }
                for (node in tree) {
                    val box = whole(node)
                    val seen = node.boundsInRoot
                    val chain = ancestors(node).toList()
                    val editable = node.config.contains(SemanticsActions.SetText)
                    val layouts = CaptureKit.textLayouts(node)
                    if (layouts.any { it.layoutInput.density.fontScale != 2f }) {
                        report(screen, label(node), "text scale is not 200%")
                    }
                    if ((node.id in controlIds || layouts.any { it.layoutInput.text.text.isNotBlank() }) &&
                        box.width > 0f && box.height > 0f
                    ) {
                        val covered = exposure.getOrPut(node.id) { Exposure(label(node), box.height) }
                        // Follow the visible part of the box from top to bottom as the screen scrolls.
                        if (seen.height > 0f && seen.left <= box.left + tolerance && seen.right >= box.right - tolerance) {
                            val hidden = pins.filter { bar -> chain.none { it.id == bar.id } }
                                .map { it.boundsInRoot }.filter { overlaps(it, seen, tolerance) }.sortedBy { it.top }
                            var top = maxOf(seen.top, box.top)
                            fun addVisibleUntil(bottom: Float) {
                                if (top - box.top <= covered.shownTo + tolerance) {
                                    covered.shownTo = maxOf(covered.shownTo, bottom - box.top)
                                }
                            }
                            for (bar in hidden) {
                                addVisibleUntil(bar.top)
                                top = maxOf(top, bar.bottom)
                            }
                            if (top < seen.bottom) addVisibleUntil(minOf(seen.bottom, box.bottom))
                        }
                    }
                    if (editable && node.id in controlIds) {
                        val name = label(node)
                        if (!node.config.contains(SemanticsActions.OnClick)) {
                            if (box.width < 48f * density - tolerance || box.height < 48f * density - tolerance) {
                                report(screen, name, "touch size ${(box.width / density).toInt()}x${(box.height / density).toInt()} dp")
                            }
                            if (box.left < frame.boundsInRoot.left + 16f * density - tolerance ||
                                box.right > frame.boundsInRoot.right - 16f * density + tolerance) {
                                report(screen, name, "less than 16 dp from a side edge")
                            }
                        }
                        for (other in controls) {
                            if (chain.any { it.id == other.id } || ancestors(other).any { it.id == node.id }) continue
                            if (other.config.contains(SemanticsActions.SetText) && other.id < node.id) continue
                            if (overlaps(seen, other.boundsInRoot, tolerance)) report(screen, name, "overlaps ${label(other)}")
                        }
                    }

                }
            }
            if (findings.size > reported) attempt(screen, "picture at scroll step $samples") {
                CaptureKit.save(rule, "er-linear-$screen-step-$samples", window)
            }
            val offset = position()
            val end = rule.runOnIdle { range?.maxValue?.invoke() ?: 0f }
            if (offset >= end - 1f) break
            val viewport = scrollHandle?.fetchSemanticsNode()?.boundsInRoot?.height ?: 0f
            scrollBy(maxOf(1f, viewport / 2f))
            if (position() <= offset || ++samples >= 200) {
                report(screen, "scroll area", "could not reach the end of the screen")
                break
            }
        }
        val hidden = exposure.values.filter { it.shownTo < it.height - tolerance }
        hidden.forEach {
            report(screen, it.label, "part stays clipped or under a pinned bar after scrolling")
        }
        if (hidden.isNotEmpty()) attempt(screen, "picture at end of scroll") {
            CaptureKit.save(rule, "er-linear-$screen-end", window)
        }
    }
}
