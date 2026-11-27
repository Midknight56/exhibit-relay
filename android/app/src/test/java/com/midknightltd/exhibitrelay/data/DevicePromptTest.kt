package com.midknightltd.exhibitrelay.data

import android.graphics.Bitmap
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.exhibitrelay.ui.Seed
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * On a real phone (Count My Hours, 25 Nov) the phone model copied the schema text in a prompt back as its answer, so
 * nothing could be read. Every phone read here pasted the raw schema file into its prompt. The fake model below does as
 * the real one did: a prompt that carries a schema gets that schema back.
 */
@RunWith(RobolectricTestRunner::class)
class DevicePromptTest {
    private val schemaWords = listOf("\$schema", "additionalProperties", "\$defs", "\"required\"")
    private val bowl = """{"number":{"value":"2026.1.1","quote":"2026.1.1"},""" +
        """"object_name":{"value":"Blue bowl","quote":"Blue bowl"},"date_received":{"value":"","quote":""},""" +
        """"description":{"value":"","quote":""},"location_note":{"value":"","quote":""},"donor_present":false}"""
    private val words = "Blue bowl kept with the register."

    @Before fun setUp() = TestShared.install()

    /** A phone with a model and no network. */
    private suspend fun phone(scope: CoroutineScope, vararg answers: FakeAnswer): DebugWorld {
        val world = DebugWorld(scope, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
            world = FakeWorld(deviceAvailable = true, online = false), online = false, answers = answers.toList())
        world.core.start()
        Seed.workspace(world.core)
        return world
    }

    private fun echo(id: String) = "```json\n" + com.midknightltd.exhibitrelay.logic.Shared.text("schemas/ai/$id.schema.json") + "\n```"

    private fun likeThePhone(id: String, good: String) = arrayOf(
        FakeAnswer(id, match = "\"\$id\"", text = echo(id)),
        FakeAnswer(id, text = good),
    )

    private fun cardPicture() = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)

    private fun record(world: DebugWorld): String {
        val core = world.core
        val card = assertNotNull(core.saveCard("2026.1.1\nBlue bowl"))
        val made = assertNotNull(core.approveCard(card.id, testFields("2026.1.1", "Blue bowl")))
        assertTrue(core.approveObject(made.id))
        return made.id
    }

    private fun assertPlainPrompt(prompt: String) = schemaWords.forEach { assertFalse(prompt.contains(it), "$it in $prompt") }

    @Test fun theCardFieldsAreReadByThePhoneModel() = runTest {
        val world = phone(backgroundScope, *likeThePhone(F2, bowl))
        val card = assertNotNull(world.core.saveCard("2026.1.1\nBlue bowl"))
        val proposal = assertNotNull(world.core.proposeCardFields(card.id))
        assertEquals("device", proposal.side)
        assertEquals("Blue bowl", proposal.fields.object_name.value)
        val call = world.engine.calls.single()
        assertPlainPrompt(call.prompt)
        assertTrue(call.prompt.contains("Example answer: {\"number\":"), call.prompt)
        assertTrue(call.prompt.trimEnd().endsWith("Text: \"2026.1.1\\nBlue bowl\""), call.prompt)
        assertEquals(512, call.spec.deviceAnswerTokens)
        assertEquals(0f, call.spec.temperature)
    }

    @Test fun aCardPictureIsReadByThePhoneModel() = runTest {
        val world = phone(backgroundScope, *likeThePhone(F1, """{"text":"No. O7\nL0T l-2O\nRecieved"}"""))
        val read = world.core.readCardPicture(cardPicture())
        assertEquals("No. O7\nL0T l-2O\nRecieved", (read as? CardReading.Read)?.text, read.toString())
        val call = world.engine.calls.single()
        assertPlainPrompt(call.prompt)
        assertTrue(call.prompt.contains("character for character"), call.prompt)
        assertTrue(call.prompt.contains("keep O and 0 distinct"), call.prompt)
        assertTrue(call.prompt.contains("shaped like this:\n{\"text\":"), call.prompt)
        assertEquals(512, call.spec.deviceAnswerTokens)
        assertEquals(0f, call.spec.temperature)
    }

    @Test fun aDescriptionIsDraftedByThePhoneModel() = runTest {
        val world = phone(backgroundScope, *likeThePhone(F4, """{"draft":"$words"}"""))
        val draft = world.core.draftRegisterDescription(record(world))
        assertEquals(words, draft.text, draft.reason)
        val call = world.engine.calls.single()
        assertPlainPrompt(call.prompt)
        assertTrue(call.prompt.contains("shaped like this:\n{\"draft\":"), call.prompt)
        // On the phone it called a "Brass ship lamp" a lamp "shaped like a ship's light": looks the card never gave.
        assertTrue(call.prompt.contains("Do not say what the object looks like"), call.prompt)
        assertEquals(256, call.spec.deviceAnswerTokens)
        assertEquals(0f, call.spec.temperature)
    }

    @Test fun markingCardLinesCanLeaveAnEmptyDraftSource() = runTest {
        val world = phone(backgroundScope, FakeAnswer(F4, text = """{"draft":"Kept with the register."}"""))
        val id = record(world)
        val text = "2026.1.1\nBlue bowl"
        val card = assertNotNull(world.core.saveCard(text))
        assertTrue(world.core.editCard(card.id, text, text))

        val draft = world.core.draftRegisterDescription(id)
        assertNull(draft.text)
        assertEquals("invalid_answer", draft.reason)
        val prompt = world.engine.calls.single().prompt
        assertTrue(prompt.contains("\"number\":\"\""))
        assertTrue(prompt.contains("\"object_name\":\"\""))
    }

    @Test fun fieldNamesAloneAreRefusedWhenTheSourceHasFacts() = runTest {
        val world = phone(backgroundScope, FakeAnswer(F4, text = """{"draft":"object_name description"}"""))
        val draft = world.core.draftRegisterDescription(record(world))
        assertNull(draft.text)
        assertEquals("invalid_answer", draft.reason)
    }

    /** Zero is for the phone read only: after it, and for the cloud, the feature keeps its own setting. */
    @Test fun theFeatureKeepsItsOwnTemperatureAfterAPhoneRead() = runTest {
        val world = phone(backgroundScope, FakeAnswer(F2, text = bowl))
        val card = assertNotNull(world.core.saveCard("2026.1.1\nBlue bowl"))
        world.core.proposeCardFields(card.id)
        assertNull(world.core.router.feature(F2).temperature)
    }

    @Test fun aCopiedSchemaIsStillRefused() = runTest {
        val world = phone(backgroundScope, FakeAnswer(F1, text = echo(F1)))
        assertTrue(world.core.readCardPicture(cardPicture()) is CardReading.Type)
    }

    /** A model that copies the shape back must not put its placeholder words in front of the person. */
    @Test fun aCopiedShapeIsNeverShownAsAnAnswer() = runTest {
        val world = phone(backgroundScope,
            FakeAnswer(F1, text = """{"text":"<every word on the card>"}"""),
            FakeAnswer(F4, text = """{"draft":"<one or two plain sentences>"}"""))
        val read = world.core.readCardPicture(cardPicture())
        assertTrue(read is CardReading.Type, read.toString())
        assertNull(world.core.draftRegisterDescription(record(world)).text)
    }
}
