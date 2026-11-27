package com.midknightltd.exhibitrelay.data

import kotlinx.serialization.json.jsonPrimitive

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.CardField
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.ui.Seed
import com.midknightltd.hybridkit.base.SignInState
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
class WorkspaceRaceTest {
    @Before fun setUp() = TestShared.install()

    @Test fun anEditDuringTheSyncWriteIsKeptAndSent() = runTest {
        val w = DebugWorld(backgroundScope, signedIn = true)
        w.core.start()
        w.core.setSync(false)
        Seed.workspace(w.core, "Before")
        var edit: Thread? = null
        w.store.onSave = { next ->
            if (edit == null && next.unsynced.isEmpty()) {
                edit = Thread { w.core.renameWorkspace("Saved meanwhile") }.also { it.start() }
            }
        }
        w.core.setSync(true)
        w.core.syncNow()
        assertNotNull(edit).join(5000)
        w.store.onSave = null
        w.core.syncNow()
        assertEquals("Saved meanwhile", w.core.workspace.value.record?.name)
        assertEquals("Saved meanwhile", w.store.workspace.record?.name)
        assertEquals("Saved meanwhile", w.account.written.values.single().getValue("name").jsonPrimitive.content)
    }

    @Test fun secondApprovalShowsThePairWhileSyncIsStillReading() = runTest {
        val reading = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val account = object : LocalOnlyAccount(SignInState.SignedIn("uid-test", null), acceptWrites = true) {
            override suspend fun listIds(collection: String): List<String>? {
                val ids = super.listIds(collection)
                if (collection.endsWith("/objects")) {
                    reading.complete(Unit)
                    release.await()
                }
                return ids
            }
        }
        val core = DebugWorld(backgroundScope, account = account).core
        Seed.workspace(core)
        fun approve(number: String, name: String): String {
            val card = assertNotNull(core.saveCard("$number\n$name"))
            val fields = blankFields.copy(number = CardField(number, number), object_name = CardField(name, name))
            return assertNotNull(core.approveCard(card.id, fields)).id
        }
        val first = approve("2026.14.3", "Brass ship compass")
        core.setSync(true)
        val sync = async { core.syncNow() }
        try {
            reading.await()
            val second = approve("2026-014-03", "Compass in a wooden box")
            assertEquals(1, core.registerTiles().duplicates_to_check)
            assertEquals(setOf(first, second), core.registerDuplicates().single().object_ids.toSet())
        } finally {
            release.complete(Unit)
        }
        sync.await()
        assertEquals(1, core.registerDuplicates().size)
    }
}
