package com.midknightltd.exhibitrelay.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.approveObject
import com.midknightltd.exhibitrelay.data.copyArchive
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class BoardRegisterTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val files = listOf(
        "register.export_csv" to "download",
        "register.export_json" to "download",
        "register.export_pdf" to "picture_as_pdf",
        "register.save_copy" to "save",
        "register.open_copy" to "folder_open",
    )

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun toolsAndFilterLeadToRecordsThenOneCardOfFileActions() {
        openRegister()
        val tools = listOf("import.title", "locations.title", "history.title").map { boardBounds(button(it)) }
        val d = rule.density.density
        for ((left, right) in tools.zipWithNext()) {
            assertEquals(left.top, right.top, 1f)
            assertTrue(right.left - left.right >= 11.5f * d)
        }
        val filter = rule.onNodeWithText(S("register.filter"))
        val ledger = rule.onNodeWithTag("ledger")
        assertTrue(tools.last().bottom < boardBounds(filter).top)
        assertAbove(filter, rule.onNodeWithText(S("register.rows")))
        assertAbove(rule.onNodeWithText(S("register.rows")), ledger)
        assertAbove(ledger, button("register.export_csv"))
        rule.onNode(hasTestTag("ledger-row") and hasText("Tin lantern") and hasText(S("object.reviewed"))).assertExists()
        rule.onNode(hasTestTag("ledger-row") and hasText("Brass ship compass") and hasText(S("object.approved"))).assertExists()

        val card = hasTestTag("register-file-actions")
        val dividers = rule.onAllNodes(hasTestTag("file-row-divider") and hasAnyAncestor(card), useUnmergedTree = true)
        dividers.assertCountEquals(files.size - 1)
        for ((index, file) in files.withIndex()) {
            val (key, icon) = file
            val row = button(key)
            val rowText = hasText(S(key))
            rule.onNode(rowText and hasClickAction() and hasAnyAncestor(card)).assertExists()
            val label = rule.onNode(rowText and hasAnyAncestor(card), useUnmergedTree = true)
            val icons = rule.onAllNodes(hasTestTag("icon:$icon") and hasAnyAncestor(card), useUnmergedTree = true)
            val leading = if (index == 1) icons.onLast() else icons.onFirst()
            val iconBox = boardBounds(leading)
            val words = boardBounds(label)
            assertTrue(iconBox.right < words.left)
            assertTrue(iconBox.top < words.bottom && iconBox.bottom > words.top)
            if (index > 0) {
                val previous = button(files[index - 1].first)
                assertAbove(previous, dividers[index - 1])
                assertAbove(dividers[index - 1], row)
                assertTrue(boardBounds(row).top - boardBounds(previous).bottom >= 11.5f * d)
            }
        }
        val shareNote = rule.onNodeWithText(S("export.leaves"))
        val objectRow = button("object.title")
        rule.onNode(hasText(S("object.title")) and hasClickAction() and
            hasAnyAncestor(hasTestTag("register-object-action")) and !hasAnyAncestor(card)).assertExists()
        assertAbove(button("register.open_copy"), shareNote)
        assertAbove(shareNote, objectRow)
        CaptureKit.save(rule, "er-board-register")
        objectRow.performScrollTo()
        CaptureKit.save(rule, "er-board-register-end")

        rule.onNode(hasSetTextAction() and hasContentDescription(S("register.filter")))
            .performScrollTo().performTextReplacement("missing object")
        assertAbove(rule.onNodeWithText(S("register.no_matches")), button("register.export_csv"))
        ledger.assertDoesNotExist()
    }

    @Test fun emptyRegisterKeepsTheFileActionsBelowTheEmptyMessage() {
        openRegister(seed = false)
        assertAbove(rule.onNodeWithText(S("register.empty")), button("register.export_csv"))
    }

    @Test fun restoreChoicesAndFailureStayBetweenFilesAndObjectRecord() {
        val finishShare = CountDownLatch(1)
        val shareContext = object : ContextWrapper(rule.activity) {
            override fun getCacheDir(): File {
                // Let the reading mark stay on screen until it has been measured.
                check(finishShare.await(15, TimeUnit.SECONDS))
                return super.getCacheDir()
            }

            override fun startActivity(intent: Intent) {
                if (intent.action != Intent.ACTION_CHOOSER) super.startActivity(intent)
            }
        }
        val core = openRegister(context = shareContext)
        val ready = hasText(S("restore.ready").substringBefore('{').trimEnd(), substring = true)
        chooseCopy(ready) { file -> file.outputStream().use { core.copyArchive(it) } }
        val shareNote = rule.onNodeWithText(S("export.leaves"))
        val kept = rule.onNodeWithText(S("restore.kept"))
        val open = button("restore.open")
        val keep = button("restore.keep")
        val objectRow = button("object.title")
        assertAbove(shareNote, rule.onNode(ready))
        assertAbove(rule.onNode(ready), kept)
        assertAbove(kept, open)
        assertAbove(open, keep)
        assertAbove(keep, objectRow)

        val reading = hasContentDescription(S("common.reading"))
        try {
            button("register.export_csv").performScrollTo().performClick()
            rule.waitUntil(5_000) { rule.onAllNodes(reading).fetchSemanticsNodes().isNotEmpty() }
            assertAbove(shareNote, rule.onNode(reading))
            assertAbove(rule.onNode(reading), rule.onNode(ready))
        } finally {
            finishShare.countDown()
        }
        rule.waitUntil(5_000) { rule.onAllNodes(reading).fetchSemanticsNodes().isEmpty() }

        val failed = hasText(S("restore.bad"))
        chooseCopy(failed) { it.writeText("invalid copy") }
        assertAbove(shareNote, rule.onNode(failed))
        assertAbove(rule.onNode(failed), objectRow)
        rule.onNode(ready).assertDoesNotExist()
    }

    @Test fun reviewListStillOnlyShowsRecordsInReview() {
        openRegister(reviewOnly = true)
        rule.onNodeWithText(S("workspace.records_in_review")).assertExists()
        assertAbove(rule.onNodeWithText(S("register.filter")), rule.onNodeWithTag("ledger"))
        rule.onNode(hasTestTag("ledger-row") and hasText("Tin lantern")).assertExists()
        rule.onNode(hasTestTag("ledger-row") and hasText("Brass ship compass")).assertDoesNotExist()
        for (key in listOf("import.title", "locations.title", "history.title", "object.title") + files.map { it.first }) {
            button(key).assertDoesNotExist()
        }
    }

    private fun openRegister(seed: Boolean = true, reviewOnly: Boolean = false, context: Context? = null): Core {
        val core = DebugWorld(scope).core
        runBlocking { core.start() }
        Seed.workspace(core)
        if (seed) {
            core.seedBoardRecord("2025.3.1", "Tin lantern", "Small tin lantern with a glass door")
            val compass = core.seedBoardRecord("2026.14.3", "Brass ship compass")
            check(core.approveObject(compass))
        }
        rule.setContent {
            CompositionLocalProvider(LocalContext provides (context ?: LocalContext.current)) {
                ExhibitRelayApp(core, Screen.Register(reviewOnly))
            }
        }
        return core
    }

    private fun chooseCopy(message: SemanticsMatcher, write: (File) -> Unit) {
        val file = File.createTempFile("board-register-", ".json", rule.activity.cacheDir)
        try {
            write(file)
            button("register.open_copy").performScrollTo().performClick()
            rule.runOnIdle {
                val shadow = shadowOf(rule.activity)
                val request = checkNotNull(shadow.nextStartedActivityForResult)
                shadow.receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            }
            rule.waitUntil(5_000) { rule.onAllNodes(message).fetchSemanticsNodes().isNotEmpty() }
        } finally {
            file.delete()
        }
    }

    private fun button(key: String) = rule.onNode(hasText(S(key)) and hasClickAction())

    private fun assertAbove(before: SemanticsNodeInteraction, after: SemanticsNodeInteraction) {
        assertTrue("${before.fetchSemanticsNode().config} should be above ${after.fetchSemanticsNode().config}",
            boardBounds(before).bottom <= boardBounds(after).top)
    }
}
