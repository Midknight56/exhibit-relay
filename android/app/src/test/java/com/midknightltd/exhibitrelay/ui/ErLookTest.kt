package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.midknightltd.exhibitrelay.logic.ObjectRecord
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs

// His point (24 Nov 2026): the number on a tag ran left into the ring and dot instead of lining up. The tag starts at
// the card's content edge, the ring does not overlap the number, the number is centred on the ring, and the name under
// the tag starts where the number starts (within 2 dp). Also: the redesign's own colours match shared/tables/theme.json.
@RunWith(RobolectricTestRunner::class)
class ErLookTest {
    @get:Rule val rule = createComposeRule()
    @Before fun setUp() = TestShared.install()

    private val record = ObjectRecord(
        id = "o1", number = "2026.14.3", name = "Brass ship compass", description = "", description_state = "none",
        status = "approved", card_ids = emptyList(), place_id = null, created_at = "2026-11-24T00:00:00Z",
        updated_at = "2026-11-24T00:00:00Z", revision = 1,
    )

    private fun bounds(tag: String): List<Rect> = rule.onAllNodesWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot }

    private fun checkTags(picture: String) {
        rule.setContent {
            ProvideAppPalette {
                androidx.compose.foundation.layout.Column {
                    RecordTag(record)
                    RecordTag(record, duplicate = true)
                }
            }
        }
        rule.waitForIdle()
        CaptureKit.save(rule, picture)
        val density = rule.density.density
        val boxes = bounds("tag-card-content")
        val rings = bounds("tag-ring")
        val numbers = bounds("tag-num")
        val names = bounds("tag-name")
        assertEquals(2, rings.size)
        val faults = mutableListOf<String>()
        for (i in rings.indices) {
            val (box, ring, num, name) = listOf(boxes[i], rings[i], numbers[i], names[i])
            if (ring.left < box.left - 0.5f) faults += "tag $i: ring ${(box.left - ring.left) / density} dp past the content edge"
            if (num.left < ring.right) faults += "tag $i: number overlaps the ring"
            val off = abs(num.center.y - ring.center.y) / density
            if (off > 2f) faults += "tag $i: number $off dp off the ring's centre line"
            val gap = (name.left - num.left) / density
            if (abs(gap) > 2f) faults += "tag $i: name starts $gap dp from the number"
        }
        assertEquals(emptyList<String>(), faults)
    }

    @Test fun lightTagStartsAtTheEdgeAndItsNumberLinesUpWithTheName() = checkTags("er-tag-light")

    @Config(qualifiers = "night")
    @Test fun darkTagStartsAtTheEdgeAndItsNumberLinesUpWithTheName() = checkTags("er-tag-dark")

    @Test fun erColoursMatchTheThemeFile() {
        val shared = File(System.getProperty("shared.dir"))
        val theme = kotlinx.serialization.json.Json.parseToJsonElement(shared.resolve("tables/theme.json").readText()).jsonObject
        val name = theme.getValue("default").jsonPrimitive.content
        val palette = theme.getValue("palettes").jsonObject.getValue(name).jsonObject
        for ((mode, colors) in listOf("light" to GeneratedErTheme.light!!, "dark" to GeneratedErTheme.dark!!)) {
            val set = palette.getValue(mode).jsonObject
            val ours = mapOf("hair" to colors.hair, "tag_paper" to colors.tagPaper, "tag_ink" to colors.tagInk,
                "tag_device" to colors.tagDevice, "duplicate" to colors.duplicate, "approved" to colors.approved)
            for ((role, color) in ours) {
                val hex = set.getValue(role).jsonPrimitive.content
                assertEquals("$mode $role", Color(("FF" + hex.drop(1)).toLong(16)).toArgb(), color.toArgb())
            }
        }
        assertTrue(TagNumberX.value > 0f)
    }
}
