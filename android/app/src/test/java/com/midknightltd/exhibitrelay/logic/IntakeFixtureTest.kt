package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

internal val fixtureJson = Json { encodeDefaults = true }
internal fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
internal inline fun <reified T> JsonElement.decode(): T = fixtureJson.decodeFromJsonElement(this)
internal inline fun <reified T> T.encode(): JsonElement = fixtureJson.encodeToJsonElement(this)

class IntakeFixtureTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun allSixtyRecordsMatchExactly() {
        val box = TestShared.fixture("intake/box.json")
        val expected = TestShared.fixture("intake/expected.json")
        val objects = box.getValue("objects").decode<List<ObjectRecord>>()
        val cards = box.getValue("cards").decode<List<CardRecord>>()
        val places = box.getValue("places").decode<List<PlaceRecord>>()
        assertEquals(60, objects.size)
        assertEquals(expected.getValue("duplicates"), duplicateGroups(objects).encode())
        val unknowns = objects.map { record ->
            buildJsonObject {
                put("id", record.id)
                put("missing", objectUnknowns(record, cards, places).encode())
            }
        }.filter { it.getValue("missing").jsonArray.isNotEmpty() }
        assertEquals(expected.getValue("unknowns"), JsonArray(unknowns))
        for (card in cards) {
            for (field in card.fields.asMap().values) {
                assertEquals(field, checkField(card.transcript, field), card.id)
            }
        }

        val workspace = WorkspaceRecords(emptyList(), cards, objects, places, emptyList())
        val exported = exportJson(workspace)
        assertEquals(exported, exportJson(importJson(exported)))
    }

    @Test fun tilesCountReviewDuplicatesAndMissingProof() {
        val records = TestShared.fixture("logic/domain_records.json")
        val card = records.getValue("cards").decode<CardRecord>()
        val record = records.getValue("objects").decode<ObjectRecord>()
        val place = records.getValue("places").decode<PlaceRecord>()
        val cards = listOf(card, card.copy(id = "new", state = "new"), card.copy(id = "read", state = "read"))
        val objects = listOf(
            record.copy(id = "a", status = "draft", card_ids = emptyList()),
            record.copy(id = "b", status = "reviewed", place_id = null),
            record.copy(id = "c", status = "approved"),
        )
        assertEquals(WorkspaceTiles(2, 2, 1, 2), workspaceTiles(cards, objects, listOf(place)))
        assertEquals(WorkspaceTiles(0, 0, 0, 0), workspaceTiles(emptyList(), emptyList(), emptyList()))
    }
}
