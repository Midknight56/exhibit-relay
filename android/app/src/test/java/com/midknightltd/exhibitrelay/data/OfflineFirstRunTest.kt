package com.midknightltd.exhibitrelay.data


import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.ui.Seed
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlinx.coroutines.test.runTest
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
class OfflineFirstRunTest {
    @Before fun setUp() = TestShared.install()

    @Test fun theOfflineWorkspaceReachesTheAccountAndAReplayDoesNotDuplicateIt() = runTest {
        val w = DebugWorld(backgroundScope, online = false, signedIn = true)
        w.core.start()
        Seed.workspace(w.core, "Offline workspace")
        assertTrue(w.account.written.isEmpty())
        val pending = w.store.workspace
        w.setOnline(true)
        w.core.onSignal()
        assertEquals(1, w.account.written.size)
        val saved = w.account.written.toMap()
        w.store.workspace = pending
        val restarted = Core(w.env)
        restarted.start()
        assertEquals(saved, w.account.written)
        assertTrue(restarted.workspace.value.unsynced.isEmpty())
    }

}
