package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.F1
import com.midknightltd.exhibitrelay.data.F2
import com.midknightltd.exhibitrelay.data.F4
import com.midknightltd.exhibitrelay.data.F5
import com.midknightltd.exhibitrelay.data.MODEL_TEST
import com.midknightltd.exhibitrelay.data.answerEligibility
import com.midknightltd.exhibitrelay.data.setCloudHelp
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.logic.TestShared
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.hybridkit.preview.Payload
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@RunWith(RobolectricTestRunner::class)
// Native graphics so the saved pictures show the sheet as a phone draws it.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class RememberTickTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After fun tearDown() = scope.cancel()
    @Before fun setUp() = TestShared.install()

    @Test fun noFeatureShowsTheRememberTickOrGrantsAStandingYes() {
        val core = DebugWorld(scope).core
        runBlocking { core.start() }
        core.answerEligibility(true, "US")
        core.setCloudHelp(true)
        rule.setContent { ProvideAppPalette { UpSheetHost(core) } }

        for (feature in listOf(F1, F2, F4, F5, MODEL_TEST)) {
            val answer = CompletableDeferred<Decision>()
            rule.runOnIdle {
                core.sheetFlow.value = Core.SheetRequest(Payload(feature, "Brass compass on shelf B2."), answer)
            }
            rule.onNodeWithTag("up-send").assertIsDisplayed()
            if (feature == F1) CaptureKit.save(rule, "er-port-remember-tick")
            rule.onNodeWithTag("up-dont-ask").assertDoesNotExist()
            assertFalse(core.whatGoesUp.canRemember(feature), feature)
            rule.onNodeWithTag("up-send").performClick()
            assertEquals(Decision.SEND, runBlocking { withTimeout(5_000) { answer.await() } })
            assertFalse(feature in core.consent.textFeatures, feature)
        }
    }
}
