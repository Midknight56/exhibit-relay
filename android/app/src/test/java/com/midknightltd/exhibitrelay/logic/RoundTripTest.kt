package com.midknightltd.exhibitrelay.logic

import kotlinx.serialization.json.*
import kotlin.test.*

class RoundTripTest {
    @BeforeTest fun install() = TestShared.install()

    @Test fun canonicalBytesMatchTypeScript() {
        val records = TestShared.fixture("logic/domain_records.json")
        val cases = TestShared.fixture("logic/round_trip_cases.json")
        val card = JsonObject(records.getValue("cards").jsonObject + cases.getValue("device_only").jsonObject).decode<CardRecord>()
        val record = records.getValue("objects").decode<ObjectRecord>()
        val history = records.getValue("history").decode<HistoryRecord>()
        val workspace = WorkspaceRecords(
            listOf(records.getValue("settings").decode()),
            listOf(card),
            listOf(record.copy(id = "obj-z", unknowns = cases.getValue("unknowns").decode()), record),
            listOf(records.getValue("places").decode()),
            listOf(history.copy(id = "hist-z", new = "approved", at = "2026-11-20T15:01:00.000Z"), history),
        )
        val exported = exportJson(workspace)
        assertEquals(cases.str("canonical"), exported)
        val imported = importJson(exported)
        assertEquals(exported, exportJson(imported))
        assertEquals(record.card_ids, imported.objects.first().card_ids)
        assertEquals(record.place_id, imported.objects.first().place_id)
        assertEquals(workspace.history.reversed(), imported.history)
        assertNull(imported.cards.single().photo_local_id)
        assertNull(imported.objects.last().unknowns)
        assertEquals(cases.getValue("device_only").jsonObject.str("photo_local_id"), workspace.cards.single().photo_local_id)
    }

    @Test fun rejectsMalformedMissingAndInvalidRecords() {
        val canonical = TestShared.fixture("logic/round_trip_cases.json").str("canonical")
        assertFails { importJson("{") }
        assertFails { importJson("{}") }
        assertFails { importJson(canonical.replace("\"name\":\"Brass ship lantern\"", "\"name\":\"\"")) }
        assertFails { importJson(canonical.replace("\"id\":\"obj-z\"", "\"id\":\"obj-1\"")) }
    }
}
