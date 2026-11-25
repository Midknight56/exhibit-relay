package com.midknightltd.exhibitrelay.data

import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.ai.FirebaseEngine
import com.midknightltd.hybridkit.ai.InstanceSpec
import com.midknightltd.hybridkit.ai.answerSchemaFromText
import com.midknightltd.hybridkit.ai.withoutBounds
import com.midknightltd.hybridkit.core.DeviceOption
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Each registered answer schema must become the cloud generation config and the kit's schema form.
 */
@RunWith(RobolectricTestRunner::class)
class CloudSchemaTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Before fun setUp() = TestShared.install()
    @After fun tearDown() = scope.cancel()

    @Test fun everyRegisteredAnswerSchemaBuildsCloudConfigAndConverts() {
        val world = DebugWorld(scope)
        runBlocking { world.core.start() }
        val failures = listOf(F1, F2, F4, F5).mapNotNull { id ->
            val feature = world.core.router.feature(id)
            val text = assertNotNull(feature.answerSchema, "$id has an answer schema")
            val errors = mutableListOf<String>()
            if ("\$ref" in text) errors += "registered answer schema still contains \$ref"
            runCatching {
                FirebaseEngine.cloudConfig(InstanceSpec(
                    feature = feature.id,
                    mode = feature.mode,
                    cloudModel = "schema-test-model",
                    deviceOption = DeviceOption.PREVIEW,
                    maxOutputTokens = feature.maxOutputTokens,
                    temperature = feature.temperature,
                    deviceAnswerTokens = feature.deviceAnswerTokens,
                    answerSchema = text,
                ))
            }.onFailure { errors += "cloud config threw: ${it.message}" }
                .onSuccess { config ->
                    if (runCatching { config.toBuilder().responseJsonSchema }.getOrNull() == null) {
                        errors += "cloud config did not convert the answer schema"
                    }
                }
            runCatching { answerSchemaFromText(text).withoutBounds() }
                .onFailure { errors += "answer schema conversion threw: ${it.message}" }
            errors.takeIf { it.isNotEmpty() }?.joinToString("; ")?.let { "$id: $it" }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
