package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.F1
import com.midknightltd.exhibitrelay.data.F2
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
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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

    @Test fun fieldsTextDoesNotShowTheRememberTickOrGrantAStandingYes() {
        val world = DebugWorld(scope)
        runBlocking { world.core.start() }
        world.core.answerEligibility(true, "US")
        world.core.setCloudHelp(true)
        val answer = CompletableDeferred<Decision>()
        world.core.sheetFlow.value = Core.SheetRequest(Payload(F2, "Field text"), answer)
        rule.setContent { ProvideAppPalette { UpSheetHost(world.core) } }

        rule.onNodeWithTag("up-dont-ask").assertDoesNotExist()
        CaptureKit.save(rule, "er-upsheet-find-fields-390")
        rule.onNodeWithTag("up-send").performClick()

        assertFalse(F2 in world.core.consent.textFeatures)
    }

    @Test fun cardTextShowsTheRememberTick() {
        val world = DebugWorld(scope)
        runBlocking { world.core.start() }
        world.core.answerEligibility(true, "US")
        world.core.setCloudHelp(true)
        world.core.sheetFlow.value = Core.SheetRequest(Payload(F1, "Card text"), CompletableDeferred())
        rule.setContent { ProvideAppPalette { UpSheetHost(world.core) } }

        rule.onNodeWithTag("up-dont-ask").assertExists()
        CaptureKit.save(rule, "er-upsheet-card-text-390")
    }
}
