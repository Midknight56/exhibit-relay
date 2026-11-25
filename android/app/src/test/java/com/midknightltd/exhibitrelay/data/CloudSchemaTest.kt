package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.ai.answerSchemaFromText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * The real cloud engine turns each feature's answer schema into the model's schema on every cloud call, and it stops at
 * once on a "$ref" (the kit wants the flat wire schema). On a Pixel the release APK's Find fields sent nothing and said
 * "Some fields could not be filled": the F2 file has "$ref" links, the engine threw, and no call was made. The test
 * fakes never ran that conversion. Every feature's registered answer schema must convert.
 */
@RunWith(RobolectricTestRunner::class)
class CloudSchemaTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun everyRegisteredAnswerSchemaConvertsForTheCloud() {
        val world = DebugWorld(scope)
        runBlocking { world.core.start() }
        val failures = listOf(F1, F2, F4, F5).mapNotNull { id ->
            val text = assertNotNull(world.core.router.feature(id).answerSchema, "$id has an answer schema")
            runCatching { answerSchemaFromText(text) }.exceptionOrNull()?.let { "$id: ${it.message}" }
        }
        assertEquals(emptyList<String>(), failures)
    }
}
