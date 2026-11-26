package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.ApprovedFields
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.CardFields
import com.midknightltd.exhibitrelay.logic.stringValue
import com.midknightltd.exhibitrelay.logic.checkDeviceDraft
import com.midknightltd.exhibitrelay.logic.Shared
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import com.midknightltd.hybridkit.guard.SalvageResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
class MessyReadsTest {
    @BeforeTest fun setup() = TestShared.install()

    private fun rows(prefix: String) = Shared.element("fixtures/messy-reads.json").jsonArray
        .map { it.jsonObject }.filter { it.stringValue("id")!!.startsWith(prefix) }

    private suspend fun core(scope: CoroutineScope, feature: String, raw: String): Core {
        val core = DebugWorld(scope, online = false, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true, online = false),
            answers = listOf(FakeAnswer(feature, onSide = "ON_DEVICE", text = raw))).core
        core.start()
        assertTrue(core.createRegister("Box", "year.lot.item"))
        return core
    }

    @Test fun fieldsFromPhoneReplies() = runTest {
        for (row in rows("fields")) {
            val id = row.stringValue("id")
            val core = core(backgroundScope, F2, row.stringValue("raw")!!)
            val card = assertNotNull(core.saveCard(row.stringValue("input")!!))
            val answer = core.proposeCardFields(card.id)
            val expected = row.getValue("expected")
            if (expected == JsonNull) assertNull(answer, id)
            else for ((name, value) in expected.jsonObject) {
                assertEquals(value.jsonPrimitive.content, answer?.fields?.asMap()?.get(name)?.value, "$id $name")
            }
            row["leftOut"]?.jsonArray?.let { leftOut ->
                assertEquals(leftOut.map { it.jsonPrimitive.content }, answer?.refused, id)
            }
        }
    }

    @Test fun draftsFromPhoneReplies() = runTest {
        for (row in rows("draft")) {
            val id = row.stringValue("id")
            val core = core(backgroundScope, F4, row.stringValue("raw")!!)
            val fields = row.stringValue("input")!!.lineSequence().associate {
                it.substringBefore(':') to it.substringAfter(':').trim()
            }
            val approved = ApprovedFields(fields["number"].orEmpty(), fields["object_name"].orEmpty(),
                fields["date_received"].orEmpty(), fields["description"].orEmpty(), fields["location_note"].orEmpty())
            val raw = row.stringValue("raw")!!
            val shape = assertNotNull(core.guard.shape("ai/f4_description.schema.json", raw), id)
            val repaired = assertIs<SalvageResult.Ok>(core.guard.salvageDeviceAnswer("ai/f4_description.schema.json", shape), id)
            val expected = row.getValue("expected").jsonPrimitive.contentOrNull
            assertEquals(expected, checkDeviceDraft(repaired.value, approved).stringValue("draft"), id)

            // The saved record requires a number and name. Add them only for the read through the screen's entry point.
            val saved = fields + mapOf("number" to (fields["number"] ?: "99.99.99"),
                "object_name" to (fields["object_name"] ?: "Register entry"))
            val card = assertNotNull(core.saveCard(saved.values.joinToString("\n")), id)
            fun field(name: String) = saved[name].orEmpty().let { CardField(it, it) }
            val record = assertNotNull(core.approveCard(card.id, CardFields(field("number"), field("object_name"),
                field("date_received"), field("description"), field("location_note"))), id)
            assertTrue(core.approveObject(record.id), id)
            assertEquals(expected, core.draftRegisterDescription(record.id).text, id)
        }
    }
}
