package com.midknightltd.exhibitrelay.data

import android.graphics.Bitmap
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.core.Mode
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.preview.Payload
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PrivateFieldsTest {
    @Before fun setUp() = TestShared.install()

    @Test fun markedLinesAndPictureStayLocalAndF2NeedsAnExplicitYes() = runTest {
        val w = DebugWorld(backgroundScope, signedIn = true, answers = listOf(
            FakeAnswer("f2_fields", text = """{"object_name":{"value":"Blue bowl","quote":"Blue bowl"}}"""),
        ))
        val core = w.core
        core.start()
        core.setSync(false)
        assertTrue(core.createRegister("Box", "year.lot.item"))
        core.answerEligibility(true, "US")
        core.setCloudHelp(true)
        val photo = assertNotNull(core.saveCardPhoto(byteArrayOf(2, 5, 7)))
        val donor = "Donor: Person One\nGift of Person Two"
        val transcript = "2026.1.1\nBlue bowl\nDonor:  Person One\nGift of  Person Two"
        val card = assertNotNull(core.saveCard(transcript, photo, donor))
        assertNull(core.cloudRecord("uid-test", "cards/${card.id}"))
        val declined = async { core.proposeFields(card.id) }
        runCurrent()
        assertNotNull(core.sheetFlow.value).answer.complete(Decision.NOT_NOW)
        declined.await()
        assertTrue(w.engine.calls.isEmpty())

        val accepted = async { core.proposeFields(card.id) }
        runCurrent()
        val sheet = assertNotNull(core.sheetFlow.value)
        assertTrue(w.engine.calls.isEmpty())
        assertContains(sheet.payload.text, "Blue bowl")
        assertTrue(sheet.payload.attachments.isEmpty())
        val secrets = listOf("Person One", "Person Two", donor, photo, "donor_text", "photo_local_id")
        secrets.forEach { assertFalse(it in sheet.payload.text, it) }
        sheet.answer.complete(Decision.SEND)
        assertEquals("Blue bowl", accepted.await()?.object_name?.value)
        assertEquals(sheet.payload.text, w.engine.calls.single().prompt)
        assertEquals(Mode.ONLY_IN_CLOUD, w.engine.calls.single().spec.mode)
        assertFalse(w.engine.calls.single().hadImage)

        val objectRecord = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(objectRecord.id))
        core.setSync(true)
        core.syncNow()
        assertTrue(w.account.written.keys.any { "/cards/" in it })
        assertTrue(w.account.written.keys.any { "/objects/" in it })
        val written = w.account.written.values.joinToString()
        secrets.forEach { assertFalse(it in written, it) }
        assertContains(written, "\"unknowns\":null")
        assertContentEquals(byteArrayOf(2, 5, 7), core.readCardPhoto(photo))
    }

    @Test fun F1StaysOnDeviceAndF5WaitsForSignal() = runTest {
        val w = DebugWorld(backgroundScope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true), answers = listOf(
            FakeAnswer("f1_card_text", text = """{"text":"2026.1.1\nBlue bowl"}"""),
        ))
        val core = w.core
        core.start()
        core.answerEligibility(true, "US")
        core.setCloudHelp(true)
        assertTrue(core.createRegister("Box", "year.lot.item"))
        val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        assertIs<CardReading.Read>(core.readCardPicture(image))
        assertNull(core.sheetFlow.value)
        assertTrue(w.engine.calls.single().hadImage)
        assertEquals(Mode.ONLY_ON_DEVICE, w.engine.calls.single().spec.mode)
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        val objectRecord = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(objectRecord.id))
        val other = assertNotNull(core.saveCard("2026.1.2\nBlue bowl"))
        val second = assertNotNull(core.approveCard(other.id, testFields("2026.1.2", "Blue bowl")))
        assertTrue(core.approveObject(second.id))
        val digitHeavyId = "abcdabcd-1234-4000-8000-123456789012"
        val current = core.registerRecords().objects.single { it.id == second.id }
        assertTrue(core.recordDomainChange("objects/${second.id}", null))
        assertTrue(core.recordDomainChange("objects/$digitHeavyId",
            StoreJson.encodeToJsonElement(current.copy(id = digitHeavyId)).jsonObject))
        // A whole record id is not a phone number since the kit's id skip (4309c1a); the batch still sends row aliases, not ids.
        assertFalse("phone" in core.whatGoesUp.deny.findings(Payload("f5_pairs", digitHeavyId)))
        assertTrue(core.cloudOpen())

        w.setOnline(false)
        val pending = async { core.compareBatch() }
        runCurrent()
        val sheet = assertNotNull(core.sheetFlow.value)
        assertFalse(digitHeavyId in sheet.payload.text)
        assertTrue(sheet.payload.attachments.isEmpty())
        val rows = Json.parseToJsonElement(sheet.payload.text.substringAfterLast('\n')).jsonArray
        val a = rows[0].jsonObject.getValue("id").jsonPrimitive.content
        val b = rows[1].jsonObject.getValue("id").jsonPrimitive.content
        w.engine.script(FakeAnswer("f5_pairs",
            text = """{"pairs":[{"a":"$a","b":"$b","quote_a":"Blue bowl","quote_b":"Blue bowl","why":"Same words"}]}"""))
        sheet.answer.complete(Decision.SEND)
        val id = assertNotNull(pending.await())
        assertEquals(JobStatus.WAITING, w.env.jobStore.all().single { it.id == id }.status)
        assertEquals(listOf("f1_card_text"), w.engine.calls.map { it.spec.feature })
        w.setOnline(true)
        core.onSignal()
        assertEquals(JobStatus.DONE, w.env.jobStore.all().single { it.id == id }.status)
        val call = w.engine.calls.last()
        assertEquals("f5_pairs", call.spec.feature)
        assertEquals(Mode.ONLY_IN_CLOUD, call.spec.mode)
        assertEquals(sheet.payload.text, call.prompt)
        assertFalse(call.hadImage)
        val candidate = core.registerPairs(w.env.jobStore.all()).single()
        assertEquals(setOf(objectRecord.id, digitHeavyId), setOf(candidate.a, candidate.b))
    }
}
