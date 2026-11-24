package com.midknightltd.exhibitrelay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.midknightltd.exhibitrelay.logic.TestShared
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The 24 Nov 2026 redesign's Exhibit Relay parts on Android, as on web: the card text as a ruled index card (the donor
 * line tinted, with a lock), the register list with the tag and its status on one centred line, and duplicate tags on
 * one string through their rings.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h851dp")
class ErPartsTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() = TestShared.install()

    private val text = "2026.14.3\nBrass ship compass\nReceived 20 November 2026\nGiven by Ada Moreau\nShelf B2"

    private fun pixel(tag: String, xFrac: Float = 0.97f): Int {
        val bmp = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        return bmp.getPixel((bmp.width * xFrac).toInt().coerceAtMost(bmp.width - 1), bmp.height / 2)
    }

    private fun near(a: Int, b: Color) = listOf(
        abs(android.graphics.Color.red(a) - (b.red * 255).toInt()),
        abs(android.graphics.Color.green(a) - (b.green * 255).toInt()),
        abs(android.graphics.Color.blue(a) - (b.blue * 255).toInt()),
    ).all { it <= 3 }

    @Test fun theCardTextIsARuledIndexCardWithTheDonorLineTintedAndLocked() {
        var colors: ErColors? = null
        rule.setContent {
            ProvideAppPalette {
                colors = ErColors.current
                IndexCard(text = text, donorLines = setOf("Given by Ada Moreau"), quotes = listOf("Brass ship compass"))
            }
        }
        val lines = rule.onAllNodesWithTag("index-line").fetchSemanticsNodes()
        val donor = rule.onAllNodesWithTag("index-line-donor").fetchSemanticsNodes()
        assertEquals("plain lines", 4, lines.size)
        assertEquals("donor lines", 1, donor.size)
        assertEquals("one lock, on the donor line", 1, rule.onAllNodesWithTag("index-lock", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue("the card has the paper colour", near(pixel("index-card", 0.99f), colors!!.tagPaper))
        assertTrue("the donor line has the device tint", near(pixel("index-line-donor"), colors!!.tagDevice))
    }

    @Test fun aRegisterRowHasTheTagAndStatusOnOneCentredLine() {
        rule.setContent {
            ProvideAppPalette {
                Column(Modifier.padding(16.dp)) {
                    LedgerRow(number = "2026.13.1", name = "Woven loop", status = "Approved", approved = true,
                        details = listOf("Place" to "No place set."), onOpen = {})
                }
            }
        }
        val tag = rule.onNodeWithTag("tag-paper", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val pill = rule.onNodeWithTag("ledger-status", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val off = abs((tag.top + tag.bottom) / 2 - (pill.top + pill.bottom) / 2)
        assertTrue("status is $off px off the tag's centre line", off <= 2f * rule.density.density)
        assertTrue("status sits beside the tag", pill.left >= tag.right)
    }

    @Test @Config(qualifiers = "w320dp-h568dp")
    fun onANarrowPhoneWithLargeTextTheStatusDropsUnderTheTag() {
        rule.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 2f),
            ) {
                ProvideAppPalette {
                    Column(Modifier.padding(16.dp).testTag("row-box")) {
                        LedgerRow(number = "2026.14.4", name = "Compass in a wooden box", status = "Reviewed", approved = false,
                            details = listOf("Place" to "No place set."), onOpen = {})
                    }
                }
            }
        }
        val box = rule.onNodeWithTag("row-box").fetchSemanticsNode().boundsInRoot
        val pill = rule.onNodeWithTag("ledger-status", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val tag = rule.onNodeWithTag("tag-paper", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("status pill ends at ${pill.right}, past the row's ${box.right}", pill.right <= box.right + 0.5f)
        assertTrue("status pill has no width", pill.width > 20f)
        assertTrue("status is under the tag, not squeezed beside it", pill.top >= tag.bottom - 0.5f || pill.left >= tag.right)
        val word = rule.onNodeWithText("Status", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("the word Status breaks over ${word.height / pill.height} lines", word.height <= pill.height + 0.5f)
    }

    @Test fun duplicateTagsHangOnOneStringThroughTheirRings() {
        rule.setContent {
            ProvideAppPalette {
                StrungTags(listOf("2026.13.1" to "Woven loop", "2026.13.1" to "Folded paper fan"), onOpen = {})
            }
        }
        val rings = rule.onAllNodesWithTag("tag-ring", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val string = rule.onNodeWithTag("string", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(2, rings.size)
        val mid = { r: androidx.compose.ui.geometry.Rect -> (r.top + r.bottom) / 2 }
        val cx = { r: androidx.compose.ui.geometry.Rect -> (r.left + r.right) / 2 }
        assertTrue("string starts at the first ring's centre (${string.top - mid(rings[0])})", abs(string.top - mid(rings[0])) <= 2f)
        assertTrue("string ends at the last ring's centre (${string.bottom - mid(rings[1])})", abs(string.bottom - mid(rings[1])) <= 2f)
        rings.forEach { assertTrue("string runs through the ring", abs(cx(it) - cx(string)) <= 2f) }
    }
}
