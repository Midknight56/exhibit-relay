package com.midknightltd.exhibitrelay.logic

import kotlin.test.*

class DonorLinesTest {
    @Test fun ignoresCaseSpacingAndPunctuation() {
        val transcript = "Loop handle\r\nGIVEN  BY  A.Sample!\r\nShelf 8\r\nGiven by A Sample\r\nFROM B.  Sample"
        assertEquals("Loop handle\r\nShelf 8", removeDonorLines(transcript, "Given by A. Sample\nFrom B Sample"))
    }

    @Test fun removesWholeMatchedLinesAndKeepsOtherText() {
        val transcript = "  Flat top\n\nShelf 8, lower box\n"
        assertEquals(transcript, removeDonorLines(transcript, "Given by A. Sample\n!!!"))
        assertEquals(transcript, removeDonorLines(transcript, null))
        assertEquals("Flat top\nShelf 8", removeDonorLines(
            "Flat top\nGiven by A. Sample and a helper, 4 June 1987\nShelf 8", "given by a sample"))
    }
}
