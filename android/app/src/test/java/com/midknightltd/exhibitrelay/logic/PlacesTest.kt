package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class PlacesTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun movesAndRefusals() {
        val cases = TestShared.fixture("logic/place_cases.json")
        val records = TestShared.fixture("logic/domain_records.json")
        val places = TestShared.cases(cases, "places").map {
            JsonObject(records.getValue("places").jsonObject + it).decode<PlaceRecord>()
        }
        var record = records.getValue("objects").decode<ObjectRecord>().copy(place_id = null)
        val original = record
        var history = emptyList<HistoryRecord>()
        val moves = TestShared.cases(cases, "moves")
        for (row in moves) {
            val change = row.getValue("change").jsonObject
            val result = assertIs<ObjectMove>(moveObject(record, places, row.str("place_id"), change.str("id"), change.str("at")))
            assertEquals(row.str("place_id"), result.objectRecord.place_id)
            assertEquals(row.getValue("history").decode<HistoryRecord>(), result.history)
            history = appendHistory(history, result.history)
            record = result.objectRecord
        }
        assertEquals(moves.map { it.getValue("history").decode<HistoryRecord>() }, history)
        assertNull(original.place_id)
        assertEquals(original.revision + 2, record.revision)
        assertEquals(history.last().at, record.updated_at)

        for (row in TestShared.cases(cases, "refusals")) {
            val parent = row.getValue("parent_id").jsonPrimitive.contentOrNull
            assertEquals(MoveRefusal(row.str("reason")), movePlace(places, row.str("id"), parent, record.updated_at))
        }
        val root = assertIs<PlaceMove>(movePlace(places, "box", null, record.updated_at))
        assertNull(root.place.parent_id)
        assertEquals(MoveRefusal("unknown_place"), moveObject(record, places, "missing", "h", record.updated_at))
    }
}
