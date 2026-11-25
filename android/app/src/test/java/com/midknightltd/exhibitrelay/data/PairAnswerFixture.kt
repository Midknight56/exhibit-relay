package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.fake.FakeAnswer
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.queue.CloudJob
import com.midknightltd.hybridkit.queue.JobStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal class PairAnswerFixture(
    val world: DebugWorld,
    val job: CloudJob,
    val objectIds: Set<String>,
    private val aliases: List<String>,
) {
    fun pairList(quoteA: String? = "Blue bowl", why: String? = "Same words"): String {
        val pair = buildJsonObject {
            put("a", aliases[0])
            put("b", aliases[1])
            if (quoteA != null) put("quote_a", quoteA)
            put("quote_b", "Blue bowl")
            if (why != null) put("why", why)
        }
        return "[$pair]"
    }

    suspend fun runModel(answer: String): CloudJob {
        world.engine.script(FakeAnswer(F5, onSide = "IN_CLOUD", text = answer))
        world.setOnline(true)
        world.core.onSignal()
        assertEquals(F5, world.engine.calls.single().spec.feature)
        return world.env.jobStore.all().single { it.id == job.id }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun TestScope.queuePairAnswer(): PairAnswerFixture {
    val world = DebugWorld(backgroundScope)
    val core = world.core
    core.start()
    core.answerEligibility(true, "US")
    core.setCloudHelp(true)
    assertTrue(core.createRegister("Box", "year.lot.item"))
    val ids = (1..2).map { item ->
        val number = "2026.1.$item"
        val card = assertNotNull(core.saveCard("$number\nBlue bowl"))
        val record = assertNotNull(core.approveCard(card.id, testFields(number, "Blue bowl")))
        assertTrue(core.approveObject(record.id))
        record.id
    }.toSet()

    world.setOnline(false)
    val pending = async { core.compareBatch() }
    runCurrent()
    val sheet = assertNotNull(core.sheetFlow.value)
    val aliases = Json.parseToJsonElement(sheet.payload.text.substringAfterLast('\n')).jsonArray.map {
        it.jsonObject.getValue("id").jsonPrimitive.content
    }
    assertEquals(2, aliases.size)
    sheet.answer.complete(Decision.SEND)
    val id = assertNotNull(pending.await())
    val job = world.env.jobStore.all().single { it.id == id }
    assertEquals(JobStatus.WAITING, job.status)
    return PairAnswerFixture(world, job, ids, aliases)
}
