package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class CardFieldReadTest {
    @BeforeTest fun install() = TestShared.install()

    private fun field(value: String, quote: String = value) = buildJsonObject {
        put("value", value)
        put("quote", quote)
    }

    @Test fun keepsDescriptionAcrossWhitespaceRuns() {
        val answer = buildJsonObject { put("description", field("handle  cracked", "handle\t cracked")) }
        val result = checkDeviceCardFields(answer, "Note: handle\n\tcracked", emptyList())
        assertEquals(field("handle cracked", "handle\t cracked"), result.fields["description"])
        assertEquals(emptyList(), result.refused)
    }

    @Test fun keepsYearFirstDottedDates() {
        for (value in listOf("2024.12.07", "2024-12-07")) {
            val date = field(value, "2024.12.07")
            val answer = buildJsonObject { put("date_received", date) }
            val result = checkDeviceCardFields(answer, "Receipt 2024.12.07", emptyList())
            assertEquals(date, result.fields["date_received"])
            assertEquals(emptyList(), result.refused)
        }
    }

    @Test fun blanksInvalidDottedAndAmbiguousSlashDates() {
        for (value in listOf("2023.02.29", "07.12.2024", "07/12/2024")) {
            val answer = buildJsonObject { put("date_received", field(value)) }
            val result = checkDeviceCardFields(answer, "Receipt $value", emptyList())
            assertEquals(field(""), result.fields["date_received"], value)
            assertEquals(listOf("date_received"), result.refused, value)
        }
    }
}
