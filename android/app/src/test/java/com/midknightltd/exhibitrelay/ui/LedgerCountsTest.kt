package com.midknightltd.exhibitrelay.ui

import android.graphics.Bitmap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.midknightltd.exhibitrelay.data.*
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.gate.DeviceStatus
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LedgerCountsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun showsCloudAndDeviceAnswersUnderTheirFeatures() {
        TestShared.install()
        val name = "Blue bowl"
        val number = "2026.1.1"
        val draft = "The bowl is blue."
        val transcript = "$number\n$name\n20 November 2026\n$draft\nShelf B"
        val expected = mapOf(F2 to (0 to 1), F4 to (0 to 1), F5 to (0 to 1), F1 to (1 to 0), MODEL_TEST to (0 to 0))
        lateinit var core: Core

        runTest {
            val world = DebugWorld(backgroundScope, answers = listOf(
                FakeAnswer(F2, onSide = "IN_CLOUD", text = """{
                    "number":{"value":"$number","quote":"$number"},
                    "object_name":{"value":"$name","quote":"$name"},
                    "date_received":{"value":"2026-11-20","quote":"20 November 2026"},
                    "description":{"value":"$draft","quote":"$draft"},
                    "location_note":{"value":"Shelf B","quote":"Shelf B"},
                    "donor_present":false
                }"""),
                FakeAnswer(F4, onSide = "IN_CLOUD", text = """{"draft":"$draft"}"""),
                FakeAnswer(F5, onSide = "IN_CLOUD", text = """{"pairs":[]}"""),
                FakeAnswer(F1, onSide = "ON_DEVICE", text = """{"text":"$name"}"""),
            ))
            core = world.core
            core.start()
            assertTrue(core.createRegister("Box", "year.lot.item"))
            core.answerEligibility(true, "US")
            core.setCloudHelp(true)

            val card = assertNotNull(core.saveCard(transcript))
            val fields = async { core.proposeCardFields(card.id) }
            runCurrent()
            val fieldSheet = assertNotNull(core.sheetFlow.value)
            assertEquals(F2, fieldSheet.payload.feature)
            assertTrue(world.engine.calls.isEmpty())
            fieldSheet.answer.complete(Decision.SEND)
            val proposal = assertNotNull(fields.await())
            assertEquals("cloud", proposal.side)
            assertTrue(proposal.fields.asMap().values.all { it.value.isNotBlank() })
            assertTrue(world.env.jobStore.all().isEmpty())

            val record = assertNotNull(core.approveCard(card.id, proposal.fields))
            assertTrue(core.approveObject(record.id))
            val description = async { core.draftRegisterDescription(record.id) }
            runCurrent()
            assertNotNull(core.sheetFlow.value).answer.complete(Decision.SEND)
            assertEquals(draft, description.await().text)

            val otherNumber = "2026.1.2"
            val otherCard = assertNotNull(core.saveCard("$otherNumber\n$name"))
            val other = assertNotNull(core.approveCard(otherCard.id, testFields(otherNumber, name)))
            assertTrue(core.approveObject(other.id))
            val batch = async { core.compareBatch() }
            runCurrent()
            assertNotNull(core.sheetFlow.value).answer.complete(Decision.SEND)
            val jobId = assertNotNull(batch.await())
            assertEquals(JobStatus.DONE, world.env.jobStore.all().single { it.id == jobId }.status)

            world.device.status = DeviceStatus.AVAILABLE
            world.world.deviceAvailable = true
            core.gate.refresh()
            val image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            assertEquals(name, assertIs<CardReading.Read>(core.readCardPicture(image)).text)

            val counts = core.ledger.counts(expected.keys.toList())
            assertEquals(expected, counts.associate { it.feature to (it.onDevice to it.inCloud) })
        }

        rule.setContent {
            ProvideAppPalette { ProvideHead { ScreensLedger(core, onBack = {}) } }
        }
        rule.waitForIdle()
        for ((id, sides) in expected) {
            rule.onNodeWithTag("ledger-$id", useUnmergedTree = true).assertExists()
            rule.onNodeWithTag("ledger-$id-device", useUnmergedTree = true).assertTextEquals(sides.first.toString())
            rule.onNodeWithTag("ledger-$id-cloud", useUnmergedTree = true).assertTextEquals(sides.second.toString())
        }
    }
}
