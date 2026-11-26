package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class DeviceJsonTest {
    @Before fun resources() = TestShared.install()

    @Test fun wordsBeforeAndAfterAFencedListStillYieldAPair() = runTest {
        assertPairFromModel { list -> "Here it is:\n```json\n$list\n```\nDone." }
    }

    @Test fun aBareListStillYieldsAPair() = runTest {
        assertPairFromModel { it }
    }

    @Test fun aFencedObjectFromThePhoneModelFillsTheFields() = runTest {
        val answer = """{
            "number":{"value":"2026.1.1","quote":"2026.1.1"},
            "object_name":{"value":"Blue bowl","quote":"Blue bowl"},
            "date_received":{"value":"","quote":""},
            "description":{"value":"","quote":""},
            "location_note":{"value":"","quote":""},
            "donor_present":false
        }""".trimIndent()
        val proposal = assertNotNull(proposeFields("Here are the fields:\n```json\n$answer\n```"))
        assertEquals("Blue bowl", proposal.fields.object_name.value)
        assertEquals("device", proposal.side)
    }

    @Test fun aPhoneFieldWithoutItsRequiredQuoteIsRefused() = runTest {
        val proposal = assertNotNull(proposeFields("""{"object_name":{"value":"Blue bowl"}}"""))
        assertEquals("", proposal.fields.object_name.value)
        assertEquals(listOf("object_name"), proposal.refused)
    }

    @Test fun aWrappedPairWithoutItsRequiredReasonIsRefused() = runTest {
        val fixture = queuePairAnswer()
        val result = fixture.runModel("""{"pairs":${fixture.pairList(why = null)}}""")
        assertEquals(JobStatus.DONE, result.status)
        assertEquals("""{"pairs":[]}""", result.result)
        assertTrue(fixture.world.core.registerPairs(listOf(result)).isEmpty())
    }

    private suspend fun TestScope.assertPairFromModel(format: (String) -> String) {
        val fixture = queuePairAnswer()
        val result = fixture.runModel(format(fixture.pairList()))
        assertEquals(JobStatus.DONE, result.status)
        val pair = fixture.world.core.registerPairs(listOf(result)).single()
        assertEquals(fixture.objectIds, setOf(pair.a, pair.b))
    }

    private suspend fun TestScope.proposeFields(answer: String): FieldProposal? {
        val core = DebugWorld(backgroundScope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true, online = false), online = false,
            answers = listOf(FakeAnswer(F2, onSide = "ON_DEVICE", text = answer))).core
        core.start()
        assertTrue(core.createRegister("Box", "year.lot.item"))
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        return core.proposeCardFields(card.id)
    }
}
