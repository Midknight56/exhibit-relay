package com.midknightltd.exhibitrelay.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.F2
import com.midknightltd.exhibitrelay.data.F4
import com.midknightltd.exhibitrelay.debug.DebugWorld
import com.midknightltd.exhibitrelay.data.answerEligibility
import com.midknightltd.exhibitrelay.data.setCloudHelp
import com.midknightltd.hybridkit.preview.Payload
import com.midknightltd.hybridkit.preview.Decision
import com.midknightltd.exhibitrelay.logic.TestShared
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// An app may forbid "Do not ask again" for one feature (WhatGoesUp.canRememberFor); the sheet must not offer it there.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xhdpi")
class UpSheetCanRememberTest {
    @get:Rule val rule = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After fun tearDown() = scope.cancel()
    @Before fun setUp() = TestShared.install()

    @Test fun appCanHideDoNotAskAgainForOneTextFeatureOnly() {
        val core = DebugWorld(scope).core
        runBlocking { core.start() }
        core.whatGoesUp.canRememberFor = { it == F4 }
        core.answerEligibility(true, "US")
        core.setCloudHelp(true)
        rule.setContent { ProvideAppPalette { UpSheetHost(core) } }

        val refusedAsk = open(core, F2, "Brass compass on shelf B2.")
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("up-send").fetchSemanticsNodes().isNotEmpty() }
        CaptureKit.save(rule, "er-port-up-sheet-can-remember")
        rule.onNodeWithTag("up-dont-ask").assertDoesNotExist()
        rule.onNodeWithText("gemini-3.5-flash-lite").assertExists()
        rule.onNodeWithTag("up-not-now").performClick()
        rule.waitUntil(5_000) { refusedAsk.answer.isCompleted }
        core.sheetFlow.value = null

        val allowedAsk = open(core, F4, "Brass compass in a wooden case.")
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("up-send").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("up-dont-ask").assertExists()
        rule.onNodeWithTag("up-not-now").performClick()
        rule.waitUntil(5_000) { allowedAsk.answer.isCompleted }
        core.sheetFlow.value = null
    }

    private fun open(core: Core, feature: String, text: String) =
        Core.SheetRequest(Payload(feature, text), CompletableDeferred<Decision>())
            .also { core.sheetFlow.value = it }
}
