package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class NumbersTest {
    @Test fun sharedNormalisationAndPairs() {
        val fixture = TestShared.fixture("logic/numbers_cases.json")
        for (row in TestShared.cases(fixture, "normalised")) {
            assertEquals(row.str("expected"), normalise(row.str("input")), row.toString())
        }
        for (row in TestShared.cases(fixture, "pairs")) {
            assertEquals(row.getValue("match").jsonPrimitive.boolean,
                normalise(row.str("left")) == normalise(row.str("right")), row.toString())
        }
    }
}
