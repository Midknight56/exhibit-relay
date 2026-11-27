package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.approveObject
import com.midknightltd.exhibitrelay.data.confirmCard
import com.midknightltd.exhibitrelay.data.saveCard
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.CardFields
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class BoardDuplicatesTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun equalButtonsAboveTheFieldsAndSaveStaysPinned() {
        openDuplicates()
        val find = button("up.feature_f5_pairs")
        val keep = button("duplicates.keep")
        val merge = button("duplicates.merge")
        val renumber = button("duplicates.renumber")
        val save = rule.onNode(hasText(S("common.save")) and hasClickAction())
        rule.onNodeWithTag("bottom-action").assertDoesNotExist()
        save.assertDoesNotExist()
        keep.performScrollTo()

        val keepBox = boardBounds(keep)
        val mergeBox = boardBounds(merge)
        val renumberBox = boardBounds(renumber)
        val d = rule.density.density
        assertTrue(boardBounds(find).bottom <= keepBox.top)
        assertEquals(keepBox.top, mergeBox.top, 1f)
        assertEquals(keepBox.width, mergeBox.width, 1f)
        assertTrue(mergeBox.left - keepBox.right >= 11.5f * d)
        assertEquals(keepBox.left, renumberBox.left, 1f)
        assertEquals(mergeBox.right, renumberBox.right, 1f)
        assertTrue(renumberBox.top - maxOf(keepBox.bottom, mergeBox.bottom) >= 11.5f * d)

        val mergeIcon = rule.onAllNodesWithTag("icon:call_merge", useUnmergedTree = true).onFirst()
        val mergeLabel = rule.onAllNodesWithText(S("duplicates.merge"), useUnmergedTree = true).onFirst()
        assertTrue(boardBounds(mergeIcon).right < boardBounds(mergeLabel).left)

        tap(renumber)
        save.assertIsNotEnabled()
        val card = rule.onAllNodesWithTag("duplicate-card", useUnmergedTree = true).onFirst()
        val record = rule.onNodeWithText(S("history.record"))
        val field = newNumber()
        assertTrue(boardBounds(card).bottom < boardBounds(record).top)
        assertTrue(boardBounds(record).bottom < boardBounds(field).top)
        field.performScrollTo().performTextReplacement("2026.14.4")
        save.assertIsEnabled().assertIsDisplayed()
        val pin = hasTestTag("bottom-action")
        rule.onNode(hasText(S("common.save")) and hasAnyAncestor(pin)).assertExists()
        // The pinned bar sits on the bottom edge: no empty strip under it.
        assertEquals(boardBounds(rule.onRoot()).bottom, boardBounds(rule.onNode(pin)).bottom, 1f)
        val pinned = boardBounds(save)
        val scroll = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -10_000f) }
        rule.waitForIdle()
        assertTrue(boardBounds(save).top > boardBounds(rule.onRoot()).top + boardBounds(rule.onRoot()).height * 0.8f)
        CaptureKit.save(rule, "er-board-duplicates")
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        rule.waitForIdle()
        assertEquals(pinned, boardBounds(save))
        save.assertIsDisplayed()
        CaptureKit.save(rule, "er-board-duplicates-end")
    }

    @Test fun keepBothRemovesOnlyTheGroupYouChoose() {
        openDuplicates()
        tap(button("duplicates.keep"))
        rule.onAllNodesWithTag("duplicate-card", useUnmergedTree = true).assertCountEquals(1)
        rule.onNodeWithText("Compass in a wooden box").assertDoesNotExist()
        rule.onNodeWithText("Small tin lantern").assertExists()
    }

    @Test fun openingAnotherGroupClosesTheFirstAndKeepsItsDraftAndError() {
        openDuplicates()
        val save = rule.onNode(hasText(S("common.save")) and hasClickAction())
        val firstCard = rule.onAllNodesWithTag("duplicate-card", useUnmergedTree = true).onFirst()
        val lastCard = rule.onAllNodesWithTag("duplicate-card", useUnmergedTree = true).onLast()
        val firstRenumber = button("duplicates.renumber")
        val lastMerge = button("duplicates.merge", last = true)
        tap(firstRenumber)
        newNumber().performScrollTo().performTextReplacement("2026.14.3")
        save.performClick()
        val failure = rule.onNodeWithText(S("setup.save_failed"))
        failure.assertExists()
        assertTrue(boardBounds(firstCard).top < boardBounds(failure).top)
        assertTrue(boardBounds(failure).bottom < boardBounds(lastCard).top)

        tap(lastMerge)
        newNumber().assertDoesNotExist()
        rule.onAllNodes(hasText(S("common.save")) and hasClickAction()).assertCountEquals(1)
        save.assertIsEnabled()
        val keep = rule.onNodeWithText(S("common.keep"))
        val record = rule.onNodeWithText(S("history.record"))
        assertTrue(boardBounds(lastCard).bottom < boardBounds(keep).top)
        assertTrue(boardBounds(keep).bottom < boardBounds(record).top)
        assertTrue(boardBounds(failure).bottom < boardBounds(lastCard).top)

        tap(firstRenumber)
        keep.assertDoesNotExist()
        newNumber().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("2026.14.3")))
        save.assertIsEnabled()
        tap(firstRenumber)
        save.assertDoesNotExist()
        tap(lastMerge)
        save.performClick()
        rule.onAllNodesWithTag("duplicate-card", useUnmergedTree = true).assertCountEquals(1)
        rule.onNodeWithText("Compass in a wooden box").assertExists()
        save.assertDoesNotExist()
    }

    private fun openDuplicates() {
        val core = DebugWorld(scope).core
        runBlocking { core.start() }
        Seed.workspace(core)
        val compass = core.seedBoardRecord("2026.14.3", "Brass ship compass")
        val lantern = core.seedBoardRecord("2026.20.2", "Tin lantern")
        check(core.approveObject(compass))
        check(core.approveObject(lantern))
        core.seedBoardRecord("2026-014-03", "Compass in a wooden box")
        core.seedBoardRecord("2026-020-02", "Small tin lantern")
        rule.setContent { ExhibitRelayApp(core, Screen.Duplicates) }
    }

    private fun newNumber() = rule.onNode(hasSetTextAction() and hasContentDescription(S("duplicates.new_number")))

    private fun button(key: String, last: Boolean = false): SemanticsNodeInteraction {
        val nodes = rule.onAllNodes(hasText(S(key)) and hasClickAction())
        return if (last) nodes.onLast() else nodes.onFirst()
    }

    private fun tap(node: SemanticsNodeInteraction) { node.performScrollTo().performClick() }
}

internal fun Core.seedBoardRecord(number: String, name: String, description: String = ""): String {
    val card = checkNotNull(saveCard(listOf(number, name, description).filter { it.isNotEmpty() }.joinToString("\n")))
    val empty = CardField("", "")
    val fields = CardFields(CardField(number, number), CardField(name, name), empty, CardField(description, description), empty)
    return checkNotNull(confirmCard(card.id, fields)?.linkedObject).id
}

internal fun boardBounds(node: SemanticsNodeInteraction): Rect {
    val placed = node.fetchSemanticsNode()
    return Rect(placed.positionInRoot, Size(placed.size.width.toFloat(), placed.size.height.toFloat()))
}
