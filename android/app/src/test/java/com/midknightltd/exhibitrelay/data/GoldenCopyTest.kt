package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.Instant
import kotlin.random.Random
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** shared/fixtures/copy/golden_copy.json is the one copy format: web and Android open it and save it byte for byte. */
@RunWith(RobolectricTestRunner::class)
class GoldenCopyTest {
    @Before fun setUp() = TestShared.install()

    private val golden: ByteArray get() = File(TestShared.dir, "fixtures/copy/golden_copy.json").readBytes()
    private val p1 = "7a8b9cad-becf-4a7b-8c8d-9e0f1a2b3c4d"
    private val p2 = "8b9cadbe-cfd0-4b8c-9d9e-0f1a2b3c4d5e"

    @Test fun opensTheGoldenCopyWithDraftsAndPictures() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        val bytes = golden
        val ready = assertIs<RestoreOut.Ready>(core.restoreCopy(bytes.size.toLong()) { bytes.inputStream() })
        assertEquals("2026-11-22", ready.madeOn)
        assertTrue(core.openOlderWorkspace(ready.name))
        assertEquals("Harbour museum", core.workspace.value.record?.name)
        val records = core.registerRecords()
        assertEquals(listOf("approved", "new"), records.cards.map { it.state })
        assertEquals("Given by Sample Person", records.cards.single { it.state == "new" }.donor_text)
        assertEquals("year.lot.item", records.settings.single().pattern)
        assertEquals(1, records.objects.size)
        assertEquals(1, records.places.size)
        assertEquals(2, records.history.size)
        val pictures = Json.parseToJsonElement(bytes.decodeToString()).jsonObject.getValue("register").jsonObject
            .getValue("pictures").toString()
        assertContentEquals(java.util.Base64.getDecoder().decode(pictureBase64(pictures, p1)), core.readCardPhoto(p1))
        assertContentEquals(java.util.Base64.getDecoder().decode(pictureBase64(pictures, p2)), core.readCardPhoto(p2))
    }

    @Test fun savesTheGoldenCopyByteForByte() = runTest {
        val world = DebugWorld(backgroundScope, online = false)
        val bytes = golden
        val ready = assertIs<RestoreOut.Ready>(world.core.restoreCopy(bytes.size.toLong()) { bytes.inputStream() })
        assertTrue(world.core.openOlderWorkspace(ready.name))
        world.clock.ms = Instant.parse("2026-11-22T10:15:00.000Z").toEpochMilli()
        val saved = ByteArrayOutputStream().also { world.core.buildCopy(it) }.toByteArray()
        assertEquals(bytes.decodeToString(), saved.decodeToString())
    }

    @Test fun refusesATamperedOrReorderedCopy() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        val tampered = golden.decodeToString().replace("Shelf B2\",\"parent_id", "Shelf B3\",\"parent_id").toByteArray()
        assertIs<RestoreOut.Bad>(core.restoreCopy(tampered.size.toLong()) { tampered.inputStream() })
        val noHash = golden.decodeToString().replace(Regex(""","sha256":"[0-9a-f]{64}""""), "").toByteArray()
        assertIs<RestoreOut.Bad>(core.restoreCopy(noHash.size.toLong()) { noHash.inputStream() })
        assertTrue(core.olderWorkspaces().isEmpty())
    }

    /**
     * A 117 MB copy (past the old 96 MB limit) saves and opens a picture at a time. Reading it whole would hold the
     * bytes, a UTF-16 string of them and a parsed tree (over 600 MB); the heap grows far less while it opens.
     */
    @Test fun aLargeCopyStreamsInAndOut() = runTest {
        val world = DebugWorld(backgroundScope, online = false)
        val source = world.core
        assertTrue(source.createRegister("Store room", "year.item"))
        val random = Random(7)
        repeat(22) { index ->
            val picture = ByteArray(CARD_PHOTO_MAX - 1024).also(random::nextBytes)
            val id = assertNotNull(source.saveCardPhoto(picture))
            assertNotNull(source.saveCard("2026.$index\nItem $index", id))
        }
        val file = File.createTempFile("er-large-copy", ".json")
        try {
            file.outputStream().use { source.buildCopy(it) }
            assertTrue(file.length() > 100L * 1024 * 1024, "copy is ${file.length()} bytes")
            val target = DebugWorld(backgroundScope, online = false).core
            val runtime = Runtime.getRuntime()
            System.gc()
            val base = runtime.totalMemory() - runtime.freeMemory()
            var peak = base
            val sampler = Thread { while (!Thread.currentThread().isInterrupted) {
                peak = maxOf(peak, runtime.totalMemory() - runtime.freeMemory())
                try { Thread.sleep(2) } catch (_: InterruptedException) { return@Thread }
            } }.apply { isDaemon = true; start() }
            val ready = try {
                assertIs<RestoreOut.Ready>(target.restoreCopy(0L) { file.inputStream() })
            } finally { sampler.interrupt(); sampler.join() }
            val grewMb = (peak - base) / (1024 * 1024)
            assertTrue(grewMb < 400, "heap grew $grewMb MB while the copy opened")
            assertTrue(target.openOlderWorkspace(ready.name))
            assertEquals(22, target.registerRecords().cards.size)
            val first = source.registerRecords().cards.first().photo_local_id
            assertContentEquals(source.readCardPhoto(first), target.readCardPhoto(first))
        } finally {
            file.delete()
        }
    }

    @Test fun anUnknownSizeCopyIsStillCappedWhileReading() = runTest {
        val core = DebugWorld(backgroundScope, online = false).core
        val endless = object : InputStream() {
            override fun read(): Int = ' '.code
        }
        assertIs<RestoreOut.TooBig>(core.restoreCopy(0L) { endless })
    }

    private fun pictureBase64(pictures: String, id: String): String =
        Json.parseToJsonElement(pictures).let { list ->
            (list as kotlinx.serialization.json.JsonArray).map { it.jsonObject }
                .single { it.getValue("key").jsonPrimitive.content == "picture:$id" }
                .getValue("value").jsonObject.getValue("base64").jsonPrimitive.content
        }
}
