package com.midknightltd.exhibitrelay.data

import android.graphics.Bitmap
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.debug.FakeDeviceControl
import com.midknightltd.exhibitrelay.logic.*
import com.midknightltd.exhibitrelay.ui.CardTextChange
import com.midknightltd.exhibitrelay.ui.cardPhotoAfter
import com.midknightltd.exhibitrelay.ui.cardPhotoDigitWords
import com.midknightltd.hybridkit.core.Mode
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.fake.FakeWorld
import com.midknightltd.hybridkit.gate.DeviceStatus
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.runner.RunWith
import org.junit.rules.ErrorCollector
import org.junit.Rule
import org.robolectric.RobolectricTestRunner
import kotlin.test.*

@RunWith(RobolectricTestRunner::class)
class PhoneReplayTest {
    @get:Rule val mismatches = ErrorCollector()

    @BeforeTest fun setup() = TestShared.install()

    @Test fun phoneReplies() = runTest {
        val bank = Shared.element("fixtures/phone-replay-bank.json").jsonArray
        assertTrue(bank.isNotEmpty())
        for (entry in bank.map { it.jsonObject }) {
            val id = entry.getValue("id").jsonPrimitive.content
            val read = entry.getValue("read").jsonPrimitive.content
            val attempts = entry.getValue("raw").jsonArray
            val world = DebugWorld(
                backgroundScope, online = false, device = FakeDeviceControl(DeviceStatus.AVAILABLE),
                world = FakeWorld(deviceAvailable = true, online = false),
                answers = attempts.map { FakeAnswer(read, onSide = "ON_DEVICE", text = it.jsonPrimitive.content, times = 1) },
                deviceStore = MemoryStore(seed(entry, read)),
            )
            val core = world.core
            core.start()
            val shown = when (read) {
                F1 -> picture(core)
                F2 -> core.proposeCardFields(CARD)?.let { answer ->
                    buildJsonObject {
                        put("fields", StoreJson.encodeToJsonElement(answer.fields))
                        put("refused", JsonArray(answer.refused.map(::JsonPrimitive)))
                    }
                } ?: JsonNull
                F4 -> core.draftRegisterDescription(OBJECT).text?.let { draft ->
                    buildJsonObject { put("draft", draft) }
                } ?: JsonNull
                else -> error("Unknown read: $read")
            }
            assertEquals(attempts.size, world.engine.calls.size, id)
            assertTrue(world.engine.calls.all { it.spec.feature == read && it.spec.mode == Mode.ONLY_ON_DEVICE }, id)
            mismatches.checkSucceeds { assertEquals(entry.getValue("shown"), shown, id) }
        }
    }

    private suspend fun picture(core: Core): JsonElement {
        val image = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        try {
            val answer = core.readCardPicture(image)
            if (answer !is CardReading.Read) return JsonNull
            val words = cardPhotoDigitWords(cardPhotoAfter(null, CardTextChange.Photo, answer.text))
            return buildJsonObject {
                put("text", answer.text)
                put("noteWords", words?.let { JsonArray(it.map(::JsonPrimitive)) } ?: JsonNull)
            }
        } finally {
            image.recycle()
        }
    }

    private fun seed(entry: JsonObject, read: String): Workspace {
        val records = buildMap {
            when (read) {
                F2 -> {
                    val donor = entry["donorText"]?.jsonPrimitive?.contentOrNull
                    val card = CardRecord(CARD, entry.getValue("input").jsonPrimitive.content, blankFields,
                        !donor.isNullOrBlank(), "new", "typed", null, STAMP, STAMP, STAMP, 1, donor_text = donor)
                    put("cards/$CARD", StoreJson.encodeToJsonElement(card).jsonObject)
                }
                F4 -> {
                    val approved = StoreJson.decodeFromJsonElement<ApprovedFields>(entry.getValue("approved"))
                    val fields = blankFields.copy(
                        date_received = CardField(approved.date_received, approved.date_received),
                        location_note = CardField(approved.location_note, approved.location_note),
                    )
                    val card = CardRecord(CARD, listOf(approved.date_received, approved.location_note).joinToString("\n"),
                        fields, false, "approved", "typed", null, STAMP, STAMP, STAMP, 1)
                    val record = ObjectRecord(OBJECT, approved.number, approved.object_name, approved.description,
                        "approved", "approved", listOf(CARD), null, null, STAMP, STAMP, 1)
                    put("cards/$CARD", StoreJson.encodeToJsonElement(card).jsonObject)
                    put("objects/$OBJECT", StoreJson.encodeToJsonElement(record).jsonObject)
                }
            }
        }
        return Workspace(WorkspaceRecord("replay", name = "Replay", createdAt = STAMP, updatedAt = STAMP),
            domainRecords = records)
    }

    private companion object {
        const val CARD = "card"
        const val OBJECT = "object"
        const val STAMP = "2026-11-26T00:00:00.000Z"
    }
}
