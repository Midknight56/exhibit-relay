package com.midknightltd.exhibitrelay.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CardPhotoCheckTest {
    @Test fun readCardKeepsItsOriginalDigitWordsDuringEdits() {
        val cards = listOf(
            Triple("ab  O7", "ab  07", listOf("07")),
            Triple("L0T l-2O", "L0T 1-2O", listOf("L0T", "1-2O")),
            Triple("Recieved", "Received", emptyList()),
        )
        for ((card, read, digits) in cards) {
            val photo = cardPhotoAfter(null, CardTextChange.Photo, read)
            assertEquals(digits, cardPhotoDigitWords(photo))
            assertEquals(digits, cardPhotoDigitWords(cardPhotoAfter(photo, CardTextChange.Edit, card)))
        }
    }

    @Test fun eachPhotoHasItsOwnUniqueWordsInReadingOrder() {
        val first = cardPhotoAfter(null, CardTextChange.Photo, "ab  07")
        val next = cardPhotoAfter(first, CardTextChange.Photo, "L0T 1-2O, L0T\n١٢ 07 1-2O")
        assertEquals(listOf("L0T", "1-2O", "١٢", "07"), cardPhotoDigitWords(next))
        assertNull(cardPhotoAfter(next, CardTextChange.Photo, "   "))
        assertNull(cardPhotoAfter(next, CardTextChange.Photo))
    }

    @Test fun numericPunctuationAndCurrencyStayInDigitWords() {
        assertEquals(listOf("$1,250.00", "1,250", "4", "5", "12"), cardPhotoDigitWords("$1,250.00 1,250 4, 5 Total 12."))
    }

    @Test fun keepsRightQuoteInsideDigitWordAndNeverReturnsMojibake() {
        val words = cardPhotoDigitWords("L\u20198x")
        assertEquals(listOf("L\u20198x"), words)
        assertEquals(false, words.orEmpty().any { word -> word.any { it == '\u00e2' || it == '\u20ac' || it == '\u2122' } })
    }

    @Test fun pasteClearAndSaveEndTheCheckForThisCard() {
        val photo = cardPhotoAfter(null, CardTextChange.Photo, "L0T 1-2O")
        assertNotNull(photo)
        for (change in listOf(CardTextChange.Paste, CardTextChange.Edit, CardTextChange.Save)) {
            val ended = cardPhotoAfter(photo, change)
            assertNull(cardPhotoDigitWords(ended))
            assertNull(cardPhotoAfter(ended, CardTextChange.Edit, "ab  O7"))
        }
        assertNull(cardPhotoAfter(null, CardTextChange.Paste, "Recieved"))
    }
}
