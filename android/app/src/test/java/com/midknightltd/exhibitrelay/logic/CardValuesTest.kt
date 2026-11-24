package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class CardValuesTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun sharedCardFields() {
        val cases = Shared.element("fixtures/logic/card_value_cases.json").jsonArray
        for (item in cases) {
            val row = item.jsonObject
            assertEquals(row.getValue("expected").decode<CardField>(),
                checkField(row.str("transcript"), row.getValue("proposed").decode()), row.str("name"))
        }
    }
}
