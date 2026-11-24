package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
class RegisterCopyTest {
    @Before fun setUp() = TestShared.install()

    @Test fun openInFreshCoreKeepsSettingsCardsLinksHistoryAndPicture() = runTest {
        val source = DebugWorld(backgroundScope, online = false).core
        assertTrue(source.createRegister("Box", "year-lot-item"))
        val picture = byteArrayOf(1, 7, 9)
        val pictureId = assertNotNull(source.saveCardPhoto(picture))
        val card = assertNotNull(source.saveCard("2026.2.1\nBowl\nDonor: Person", pictureId, "Donor: Person"))
        val record = assertNotNull(source.approveCard(card.id, testFields("2026.2.1", "Bowl")))
        val shelf = assertNotNull(source.addPlace("Shelf"))
        assertNull(source.moveRegisterObject(record.id, shelf.id))
        assertTrue(source.approveObject(record.id))

        val bytes = source.copyBytes()
        val target = DebugWorld(backgroundScope, online = false).core
        val ready = assertIs<RestoreOut.Ready>(target.restoreCopy(bytes.size.toLong()) { bytes.inputStream() })
        assertTrue(target.openOlderWorkspace(ready.name))
        assertEquals(source.registerRecords(), target.registerRecords())
        assertEquals(listOf(card.id), target.registerRecords().objects.single().card_ids)
        assertEquals("Donor: Person", target.registerRecords().cards.single().donor_text)
        assertContentEquals(picture, target.readCardPhoto(pictureId))
        val tampered = bytes.decodeToString().replace("year-lot-item", "year.lot.item").toByteArray()
        assertIs<RestoreOut.Bad>(target.restoreCopy(tampered.size.toLong()) { tampered.inputStream() })
    }
}
