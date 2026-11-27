package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.CardFields
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.logic.blankCardField
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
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
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class BoardObjectTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val number = "2026.14.3"
    private val name = "Brass ship compass"
    private val draft = "The compass is made of brass."
    private val place = "Upper conservation room"

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    private fun show(existing: Boolean = true, withPlace: Boolean = false) {
        val core = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(online = false, deviceAvailable = true), online = false,
            answers = listOf(FakeAnswer(F4, text = """{"draft":"$draft"}""")),
        ).core
        Seed.workspace(core)
        val id = if (existing) {
            val card = assertNotNull(core.saveCard(JudgeWalkTest.FIRST, donor = JudgeWalkTest.DONOR))
            val fields = CardFields(CardField(number, number), CardField(name, name),
                blankCardField, blankCardField, blankCardField)
            val record = assertNotNull(core.confirmCard(card.id, fields)?.linkedObject)
            assertTrue(core.approveObject(record.id))
            if (withPlace) assertNull(core.moveRegisterObject(record.id, assertNotNull(core.addPlace(place)).id))
            record.id
        } else null
        rule.setContent { ExhibitRelayApp(core, Screen.ObjectDetail(id)) }
        rule.waitForIdle()
        if (existing) rule.waitUntil(5_000) { core.deviceReady }
    }

    private fun words(key: String) = rule.onNodeWithText(S(key))
    private fun button(key: String) = rule.onNode(hasText(S(key)) and hasClickAction())
    private fun field(key: String) = rule.onNode(hasContentDescription(S(key)) and hasSetTextAction())
    private fun tag(name: String) = rule.onNodeWithTag(name, useUnmergedTree = true)
    private fun top(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().positionInRoot.y
    private fun right(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().let { it.positionInRoot.x + it.size.width }
    private fun assertOrder(vararg nodes: SemanticsNodeInteraction) {
        assertTrue(nodes.map(::top).zipWithNext().all { (a, b) -> a < b }, "screen order")
    }

    @Test fun summaryPutsTheTagRulesRowsAndEqualButtonsAboveTheFields() {
        show()
        CaptureKit.save(rule, "er-board-object")
        val inSummary = hasAnyAncestor(hasTestTag("object-summary"))
        val heading = rule.onNode(hasText(name) and inSummary, useUnmergedTree = true).fetchSemanticsNode()
        assertTrue(SemanticsProperties.Heading in heading.config)
        assertEquals(Faces.serif, CaptureKit.textLayouts(heading).single().layoutInput.style.fontFamily)
        val headingNode = rule.onNode(hasText(name) and inSummary, useUnmergedTree = true)
        val status = tag("object-summary-status")
        val location = words("object.no_location")
        val sources = button("object.view_source")
        val move = button("locations.move")

        assertOrder(tag("tag-num"), headingNode, tag("object-heading-rule"), words("object.status"),
            tag("object-status-rule"), words("object.location"), sources, field("field.number"),
            field("field.object_name"), button("object.draft_description"), field("field.description"),
            words("object.links"), rule.onNode(hasText(name) and hasClickAction() and !hasSetTextAction()),
            button("object.link_card"), button("common.save"))
        rule.onNode(hasText(S("object.approved")) and hasAnyAncestor(hasTestTag("object-summary-status")),
            useUnmergedTree = true).assertExists()
        val card = tag("object-summary").fetchSemanticsNode().boundsInRoot
        val sourceBounds = sources.fetchSemanticsNode().boundsInRoot
        val moveBounds = move.fetchSemanticsNode().boundsInRoot
        assertEquals(sourceBounds.top, moveBounds.top, 0.5f)
        assertEquals(sourceBounds.width, moveBounds.width, 0.5f)
        assertTrue(moveBounds.left - sourceBounds.right >= 12 * rule.density.density - 0.5f)
        assertEquals(card.right - 12 * rule.density.density, right(status), 0.5f)
        assertEquals(right(status), right(location), 0.5f)
        assertTrue(status.fetchSemanticsNode().boundsInRoot.top < words("object.status").fetchSemanticsNode().boundsInRoot.bottom)
        assertTrue(location.fetchSemanticsNode().boundsInRoot.top < words("object.location").fetchSemanticsNode().boundsInRoot.bottom)
        assertTrue(moveBounds.right <= card.right)
        rule.onNode(hasText(S("history.title")) and hasClickAction()).assertDoesNotExist()
        tag("object-draft-card").assertDoesNotExist()

        sources.performClick()
        words("source.title").assertExists()
        rule.onAllNodesWithText("No value recorded").assertCountEquals(3)
        button("common.back").performClick()
        move.performClick()
        words("locations.title").assertExists()
        words("locations.move_to").assertExists()
    }

    @Test fun draftedDescriptionSharesTheDashedCardWithItsChipUntilEdited() {
        show()
        button("object.draft_description").performScrollTo().performClick()
        val inDraft = hasAnyAncestor(hasTestTag("object-draft-card"))
        val chip = rule.onNode(hasText(S("object.draft")) and inDraft, useUnmergedTree = true)
        val input = rule.onNode(hasContentDescription(S("field.description")) and hasSetTextAction() and inDraft)
        rule.waitUntil(5_000) { rule.onAllNodesWithText(S("object.draft")).fetchSemanticsNodes().isNotEmpty() }
        input.assertTextContains(draft).performScrollTo()
        CaptureKit.save(rule, "er-board-object-draft")
        assertOrder(button("object.draft_description"), chip, input, words("object.links"))
        input.performTextReplacement("Brass compass")
        tag("object-draft-card").assertDoesNotExist()
        words("object.draft").assertDoesNotExist()
        field("field.description").assertTextContains("Brass compass")
    }

    @Test fun newRecordKeepsItsFieldsAndHasNoSummaryOrDraftAction() {
        show(existing = false)
        assertOrder(field("field.number"), field("field.object_name"), field("field.description"), words("object.links"),
            button("object.link_card"), button("object.approve"))
        tag("object-summary").assertDoesNotExist()
        tag("object-draft-card").assertDoesNotExist()
        for (key in listOf("object.draft_description", "object.view_source", "locations.move")) button(key).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi", fontScale = 2f)
    fun aLongPlaceAndTheButtonsStackAtDoubleTextSize() {
        LinearFont.on(2f)
        try {
            show(withPlace = true)
            val label = words("object.location").fetchSemanticsNode()
            val value = rule.onNodeWithText(place).fetchSemanticsNode()
            assertTrue(value.positionInRoot.y >= label.positionInRoot.y + label.size.height)
            val sourceNode = button("object.view_source").fetchSemanticsNode()
            val moveNode = button("locations.move").fetchSemanticsNode()
            assertTrue(moveNode.positionInRoot.y - sourceNode.positionInRoot.y - sourceNode.size.height >=
                12 * rule.density.density - 0.5f)
            assertEquals(sourceNode.size.width, moveNode.size.width)
            assertEquals(emptyList(), CaptureKit.layoutProblems(rule, 320, rule.density.density))
        } finally {
            LinearFont.off()
        }
    }
}
