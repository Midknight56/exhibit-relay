package com.midknightltd.exhibitrelay.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class BoardReviewTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    private fun show(approved: Boolean = false, withPhoto: Boolean = false) {
        val core = DebugWorld(scope).core
        Seed.workspace(core)
        val photo = if (withPhoto) {
            val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
            val bytes = ByteArrayOutputStream()
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bytes))
            bitmap.recycle()
            assertNotNull(core.saveCardPhoto(bytes.toByteArray()))
        } else null
        val card = assertNotNull(core.saveCard(JudgeWalkTest.FIRST, photo = photo, donor = JudgeWalkTest.DONOR))
        if (approved) assertNotNull(core.confirmCard(card.id, blankFields))
        rule.setContent { ExhibitRelayApp(core, Screen.Review(card.id)) }
        rule.waitForIdle()
    }

    private fun top(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().positionInRoot.y

    private fun assertMarkedDonorLine() {
        val line = hasAnyAncestor(hasTestTag("index-line-donor"))
        assertEquals(1, rule.onAllNodesWithTag("index-line-donor", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNode(hasText(JudgeWalkTest.DONOR) and line, useUnmergedTree = true).assertExists()
        rule.onNode(hasTestTag("index-lock") and line, useUnmergedTree = true).assertExists()
    }

    @Test fun emptyPictureBoxIsLabeledAndSitsAboveTheTranscript() {
        show()
        CaptureKit.save(rule, "er-board-review")
        val inBox = hasAnyAncestor(hasTestTag("review-empty-picture"))
        val label = rule.onNodeWithText(S("card_review.picture"))
        val empty = rule.onNode(hasText(S("card_review.no_picture")) and inBox, useUnmergedTree = true)
        val icon = rule.onNode(hasTestTag("icon:image") and inBox, useUnmergedTree = true)
        val transcript = rule.onNodeWithText(S("card_review.transcript"))
        val card = rule.onNodeWithTag("index-card")
        val box = rule.onNodeWithTag("review-empty-picture")
        assertTrue(top(label) < top(box) && top(box) <= top(empty) && top(empty) < top(transcript))
        assertTrue(top(transcript) < top(card))
        assertTrue(icon.fetchSemanticsNode().boundsInRoot.right < empty.fetchSemanticsNode().boundsInRoot.left)
        assertMarkedDonorLine()
        rule.onNode(hasText(S("common.next")) and hasClickAction()).assertDoesNotExist()
    }

    @Test fun storedPictureSitsUnderItsLabelInPlaceOfTheEmptyBox() {
        show(withPhoto = true)
        val picture = hasContentDescription(S("card_review.picture"))
        rule.waitUntil(5_000) { rule.onAllNodes(picture).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(top(rule.onNodeWithText(S("card_review.picture"))) < top(rule.onNode(picture)))
        assertTrue(top(rule.onNode(picture)) < top(rule.onNodeWithText(S("card_review.transcript"))))
        rule.onNodeWithText(S("card_review.no_picture")).assertDoesNotExist()
        rule.onNodeWithTag("review-empty-picture").assertDoesNotExist()
    }

    @Test fun approvingTheCardKeepsTheMarkedLineVisibleOnThisDevice() {
        show(approved = true)
        assertMarkedDonorLine()
        rule.onNode(hasText(S("card_review.mark_donor_line")) and hasClickAction()).assertDoesNotExist()
    }
}
