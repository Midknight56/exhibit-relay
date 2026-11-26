package com.midknightltd.exhibitrelay.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.midknightltd.exhibitrelay.data.Core
import com.midknightltd.exhibitrelay.data.syncChipWords
import com.midknightltd.hybridkit.base.SignInState

@Composable
fun ExhibitRelayApp(
    core: Core,
    initialScreen: Screen? = null,
) = ProvideAppPalette { ProvideHead { ShellContent(core, initialScreen) } }

@Composable
private fun ShellContent(
    core: Core,
    initialScreen: Screen?,
) {
    val ws by core.workspace.collectAsState()
    val privateData by core.privateData.collectAsState()
    val loadProblem by core.loadProblem.collectAsState()

    val defaultScreen = when {
        loadProblem != null || ws.record != null -> Screen.Main(MainTab.Home)
        !ws.tourDone -> Screen.Tour
        else -> Screen.Setup
    }

    val nav = rememberNavState(initialScreen ?: defaultScreen, core)
    // After Delete my data the app starts over at the tour, as web does (it reloads the page).
    // Only on that change (the tour was done, now it is not): a screen opened on an empty workspace stays where it is.
    val tourWasDone = androidx.compose.runtime.remember { booleanArrayOf(ws.tourDone) }
    LaunchedEffect(ws.tourDone) {
        if (tourWasDone[0] && !ws.tourDone && nav.current.value !is Screen.Tour) nav.replace(Screen.Tour)
        tourWasDone[0] = ws.tourDone
    }
    val online by core.env.signal.online.collectAsState()
    val account by core.env.account.state.collectAsState()
    val sheetOpen = core.sheetFlow.collectAsState().value != null || core.conflicts.collectAsState().value.isNotEmpty()
    LaunchedEffect(online) { core.observeSignal(online) }
    val currentScreen = nav.current.value
    // The system Back goes back one screen, as the on screen back button does (it closed the whole app before).
    androidx.activity.compose.BackHandler(enabled = !sheetOpen && nav.backTarget() != null) { nav.systemBack() }

    Box(modifier = Modifier.fillMaxSize().background(Tokens.p.background)) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            // While the What goes up sheet is open, the screen behind it is hidden from the screen reader.
            .then(if (sheetOpen) Modifier.clearAndSetSemantics { } else Modifier),
    ) {
        // At a large text size the header scrolls with the page (LocalPageHead); at normal text it is pinned here.
        val header: @Composable () -> Unit = {
            Column {
                if (currentScreen is Screen.Setup) {
                    TopBar(brandOnly = true)
                } else {
                    TopBar(
                        online = online,
                        syncWords = syncChipWords(
                            privateData.consent?.syncOn == true, account is SignInState.SignedIn, core.waitingCount,
                        ),
                        syncIcon = syncChipIcon(
                            privateData.consent?.syncOn == true, account is SignInState.SignedIn, ws.unsynced.size,
                        ),
                        onOpenLedger = { nav.to(Screen.LedgerScreen) },
                    )
                    val gateNow by core.gate.state.collectAsState()
                    ModelBar(gateNow)
                }
            }
        }
        val hasHead = currentScreen !is Screen.Tour
        val headInPage = hasHead && largeText()
        if (hasHead && !headInPage) header()

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // The gap keeps content off the tab bar; a pinned step takes the tab bar's place and sits on the edge.
                .padding(bottom = if (currentScreen.tab() != null && !LocalHead.current.hasBottom) Tokens.gap else 0.dp),
        ) {
            CompositionLocalProvider(LocalPageHead provides if (headInPage) header else null) {
            when (currentScreen) {
                is Screen.Tour -> TourScreen(core = core, nav = nav)
                is Screen.Setup -> SetupScreen(core = core, nav = nav)
                is Screen.Main -> {
                    when (currentScreen.tab) {
                        MainTab.Home -> HomeScreen(core, nav)
                        MainTab.More -> ScreensMore(
                            core = core,
                            onOpenGate = { nav.to(Screen.GateScreen) },
                            onOpenLedger = { nav.to(Screen.LedgerScreen) },
                            onOpenWhatGoesUp = { ask -> nav.to(Screen.WhatGoesUpScreen(ask)) },
                            onOpenAbout = { nav.to(Screen.AboutScreen) },
                            onOpenHome = { nav.replace(Screen.Main(MainTab.Home)) },
                        )
                    }
                }
                is Screen.GateScreen -> ScreensModel(core = core, onType = { nav.to(Screen.Capture) }, onBack = { nav.back() })
                is Screen.WhatGoesUpScreen -> ScreensWhatGoesUp(core = core, onBack = { nav.back() }, ask = currentScreen.ask)
                is Screen.LedgerScreen -> ScreensLedger(core = core, onBack = { nav.back() })
                is Screen.AboutScreen -> ScreensAbout(onBack = { nav.back() })
                Screen.Capture -> CaptureScreen(core, nav)
                is Screen.Review -> ReviewScreen(core, nav, currentScreen.cardId)
                is Screen.ObjectDetail -> ObjectScreen(core, nav, currentScreen.id, currentScreen.cardId)
                is Screen.Source -> SourceScreen(core, nav, currentScreen.id)
                Screen.Duplicates -> DuplicatesScreen(core, nav)
                is Screen.Places -> PlacesScreen(core, nav, currentScreen.objectId)
                Screen.Unknowns -> UnknownsScreen(core, nav)
                is Screen.Register -> RegisterScreen(core, nav, currentScreen.reviewOnly)
                Screen.Import -> ImportScreen(core, nav)
                Screen.History -> HistoryScreen(core, nav)
            }
            }
        }

        val barTab = currentScreen.tab()
        // A task screen pins its next step at the bottom; the tab bar hides while it shows.
        if (barTab != null && !LocalHead.current.hasBottom) {
            BottomBar(
                current = barTab,
                onSelect = { tab -> nav.replace(Screen.Main(tab)) },
            )
        }
    }
    if (core.sheetFlow.collectAsState().value != null) UpSheetHost(core) else ConflictSheetHost(core)
    }
}
