package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.preview.Payload
import com.midknightltd.hybridkit.preview.PersonalDataLeak
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A donor line the person marked stays on the device: the send check holds any payload that carries it. */
@RunWith(RobolectricTestRunner::class)
class DonorHeldTest {
    @Before fun setUp() = TestShared.install()

    @Test fun holdsAPayloadWithASavedDonorLineOnADraftAndAnApprovedCard() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        assertTrue(core.createRegister("Donor test", "year.item"))
        val donor = "Given by Sample Person"
        val draft = assertNotNull(core.saveCard("1990.4.1\nPaper fan\n$donor", donor = donor))
        assertFailsWith<PersonalDataLeak> { core.whatGoesUp.ask(Payload(F4, "Describe a paper fan. $donor.")) }
        assertNotNull(core.approveCard(draft.id, testFields("1990.4.1", "Paper fan")))
        assertFailsWith<PersonalDataLeak> { core.whatGoesUp.ask(Payload(F4, "Describe a paper fan. $donor.")) }
    }
}
