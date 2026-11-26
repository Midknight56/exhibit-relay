package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.Shared
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.logic.stringValue
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class FieldProposalsTest {
    @BeforeTest fun setup() = TestShared.install()

    private val fixture get() = Shared.element("fixtures/intake/box.json").jsonObject
        .getValue("cards").jsonArray.first().jsonObject

    @Test fun keepsTheFullNumberQuoteForMarking() = runTest {
        assertEquals(CardField("2026.13.1", "No. 2026.13.1"), propose().fields.number)
    }

    @Test fun leavesAllFiveUnsupportedFieldsBlankAndReportsEachRefusal() = runTest {
        val rejected = buildJsonObject {
            put("value", "Invented")
            put("quote", "Missing quote")
        }
        val fields = fixture.getValue("fields").jsonObject.keys
        val proposal = propose(JsonObject(fields.associateWith { rejected }))
        assertEquals(fields.toList(), proposal.refused)
        assertEquals(blankFields, proposal.fields)
    }

    @Test fun keepsTheCheckedDateAndItsSourceWords() = runTest {
        assertEquals(CardField("2026-11-20", "20 November 2026"), propose().fields.date_received)
    }

    private suspend fun TestScope.propose(fields: JsonObject = fixture.getValue("fields").jsonObject): FieldProposal {
        val answer = buildJsonObject {
            for ((name, field) in fields) put(name, field)
            put("donor_present", false)
        }
        val core = DebugWorld(backgroundScope, online = false, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true, online = false),
            answers = listOf(FakeAnswer(F2, onSide = "ON_DEVICE", text = answer.toString()))).core
        core.start()
        assertTrue(core.createRegister("Box", "year.lot.item"))
        val card = assertNotNull(core.saveCard(fixture.stringValue("transcript")!!))
        return assertNotNull(core.proposeCardFields(card.id))
    }
}
