package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class CsvTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun sharedCasesAndExactlyThreeMappedBadRows() {
        val fixture = TestShared.fixture("logic/csv_cases.json")
        val place = TestShared.fixture("logic/domain_records.json").getValue("places").decode<PlaceRecord>()
        for ((name, value) in fixture) {
            val row = value.jsonObject
            val result = importCsv(row.str("csv"), row.getValue("columns").decode(), listOf(place))
            assertEquals(row["good"] ?: JsonArray(emptyList()), result.good.encode(), name)
            assertEquals(row["bad"] ?: JsonArray(emptyList()), result.bad.encode(), name)
            if (name == "mapped") assertEquals(3, result.bad.size)
            if (name == "escaped") assertEquals(row.str("csv").replace(place.id, place.label), exportCsv(result.good, listOf(place)))
        }
    }

    @Test fun everyExcessRowIsReported() {
        val limit = RegisterRules.registerLimit("csv_rows_max")
        val csv = listOf("number,name") + List(limit + 2) { "2026.7.$it,Object" }
        val result = importCsv(csv.joinToString("\n"), CsvColumns(0, 1), emptyList())
        assertEquals(limit, result.good.size)
        assertEquals(listOf(CsvIssue(limit + 2, "row_limit"), CsvIssue(limit + 3, "row_limit")), result.bad)
    }
}
