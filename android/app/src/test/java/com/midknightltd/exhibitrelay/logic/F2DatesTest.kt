package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.BeforeTest
import kotlin.test.assertEquals

/** The same cases as the web's: shared/fixtures/logic/f2_date_cases.json. */
@RunWith(RobolectricTestRunner::class)
class F2DatesTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun aDateWhoseQuoteKeepsTheWordsAroundIt() {
        val cases = TestShared.fixture("logic/f2_date_cases.json").getValue("cases").jsonArray.map { it.jsonObject }
        for (row in cases) {
            val checked = checkF2(row.getValue("answer"), row.str("transcript"))
            assertEquals(row.getValue("expected"), checked.getValue("date_received"), row.str("name"))
        }
    }
}
