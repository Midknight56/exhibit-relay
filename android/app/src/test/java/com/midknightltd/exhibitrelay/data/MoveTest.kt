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
class MoveTest {
    @Before fun setUp() = TestShared.install()

    @Test fun twoMovesAppendHistoryAndAPlaceLoopIsRefused() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        assertTrue(core.createRegister("Box", "year.lot.item"))
        val card = assertNotNull(core.saveCard("2026.1.1\nCup"))
        val record = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Cup")))
        val room = assertNotNull(core.addPlace("Room"))
        val shelf = assertNotNull(core.addPlace("Shelf", room.id))
        assertNull(core.moveRegisterObject(record.id, room.id))
        assertNull(core.moveRegisterObject(record.id, shelf.id))
        val moves = core.registerRecords().history.filter { it.action == "move" }
        assertEquals(listOf("" to room.id, room.id to shelf.id), moves.map { it.old to it.new })
        assertEquals(shelf.id, core.registerRecords().objects.single().place_id)
        assertEquals("place_loop", core.moveRegisterPlace(room.id, shelf.id))
        assertNull(core.registerRecords().places.single { it.id == room.id }.parent_id)
    }
}
