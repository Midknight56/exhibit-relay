package com.midknightltd.exhibitrelay.data

import android.graphics.Bitmap
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.*
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.*

internal fun testFields(number: String, name: String, date: String = ""): CardFields =
    CardFields(CardField(number, number), CardField(name, name), CardField(date, date), CardField("", ""), CardField("", ""))

@RunWith(RobolectricTestRunner::class)
class JourneyTest {
    @Before fun setUp() = TestShared.install()

    @Test fun aCardWithoutANumberStaysWaiting() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        assertTrue(core.createRegister("Intake box", "year.lot.item"))
        val card = assertNotNull(core.saveCard("Brass ship compass"))
        val before = core.registerRecords()
        assertNull(core.confirmCard(card.id, testFields("", "Brass ship compass")))
        assertEquals(before, core.registerRecords())
    }

    @Test fun keepingBothClearsTheGroupAndTheHomeCount() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        assertTrue(core.createRegister("Intake box", "year.lot.item"))
        val objects = listOf("2026.14.3", "2026-014-03").map { number ->
            val card = assertNotNull(core.saveCard("$number\nCompass"))
            assertNotNull(core.approveCard(card.id, testFields(number, "Compass")))
        }
        assertEquals(1, core.registerTiles().duplicates_to_check)
        assertTrue(core.keepDuplicates(objects.map { it.id }))
        assertTrue(core.registerDuplicates().isEmpty())
        assertEquals(0, core.registerTiles().duplicates_to_check)
        assertEquals(objects.toSet(), core.registerRecords().objects.toSet())
    }

    @Test fun theRegisterExportNamesItsPlace() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        assertTrue(core.createRegister("Intake box", "year.lot.item"))
        val card = assertNotNull(core.saveCard("2026.14.3\nCompass"))
        val record = assertNotNull(core.approveCard(card.id, testFields("2026.14.3", "Compass")))
        val place = assertNotNull(core.addPlace("Shelf B2"))
        assertNull(core.moveRegisterObject(record.id, place.id))
        assertEquals("number,name,description,place\r\n2026.14.3,Compass,,Shelf B2\r\n", core.exportRegisterCsv())
    }

    @Test fun sixTypedCardsSurfaceDuplicateAndMissingDateThenExport() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        assertTrue(core.createRegister("Intake box", "year.lot.item"))
        val cards = (1..6).map { i ->
            val number = "2026.14.${if (i == 2) 1 else i}"
            val date = if (i == 6) "" else "2026-11-17"
            val name = "Object $i"
            val card = assertNotNull(core.saveCard("$number\n$name\n$date"))
            card to testFields(number, name, date)
        }
        assertEquals(6, core.registerTiles().cards_waiting)
        val records = cards.map { (card, fields) -> assertNotNull(core.approveCard(card.id, fields)) }
        assertEquals(records.take(2).map { it.id }.toSet(), core.registerDuplicates().single().object_ids.toSet())
        assertTrue(UnknownKind.NO_DATE in core.registerUnknowns().getValue(records.last().id))
        assertFalse(core.approveObject(records[1].id))
        assertTrue(core.renumberObject(records[1].id, "2026.14.2"))
        assertTrue(core.registerDuplicates().isEmpty())
        records.forEach { assertTrue(core.approveObject(it.id)) }
        assertContains(core.exportRegisterCsv(), "2026.14.2")
        val exported = importJson(core.exportRegisterJson())
        assertEquals(6, exported.objects.size)
        assertEquals(6, exported.cards.size)
        assertEquals("approved", exported.objects.single { it.id == records[1].id }.status)
    }

    @Test fun offlineMissingDeviceAndEmptyReadOfferTypingAndBadCsvRowsAreListed() = runTest {
        val w = DebugWorld(backgroundScope, online = false, answers = listOf(
            FakeAnswer("f1_card_text", text = """{"text":""}"""),
        ))
        val core = w.core
        core.start()
        assertTrue(core.createRegister("Intake box", "year.lot.item"))
        val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        assertEquals(CardReading.Type("capture.model_missing"), core.readCardPicture(image))
        assertTrue(w.engine.calls.isEmpty())
        w.device.status = DeviceStatus.AVAILABLE
        w.world.deviceAvailable = true
        core.gate.refresh()
        assertEquals(CardReading.Type("reason.picture_refused"), core.readCardPicture(image))
        assertEquals(1, w.engine.calls.size)
        assertNotNull(core.saveCard("Typed card"))
        val csv = "number,name\n2026.1.1,Bowl\n,Missing number\n2026.1.2,\n2026.1.1,Duplicate"
        val preview = core.previewRegisterCsv(csv, CsvColumns(0, 1))
        assertEquals(1, preview.good.size)
        assertEquals(listOf("missing_number", "name_missing", "duplicate_in_file"), preview.bad.map { it.reason })
        assertEquals(1, core.importRegisterCsv(csv, CsvColumns(0, 1))?.good?.size)
    }
}
