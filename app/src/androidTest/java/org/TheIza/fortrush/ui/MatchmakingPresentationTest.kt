package org.TheIza.fortrush.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.TheIza.fortrush.ui.Screen.*
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Rule
import org.junit.Test

class MatchmakingPresentationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun searchingOnlyShowsTheRequestedLocalInformation() {
        compose.setContent { FortRushTheme {
            MatchmakingScreen("Mi nombre", MatchmakingStage.SEARCHING, queuePosition = 2,
                localNetworkAvailable = true, onCancel = {}, onRetry = {})
        } }
        compose.onNodeWithText("MODO LOCAL").assertIsDisplayed()
        compose.onNodeWithText("BUSCANDO RIVAL").assertIsDisplayed()
        compose.onNodeWithText("Mi nombre").assertIsDisplayed()
        compose.onNodeWithText("Buscando jugadores en tu misma red").assertIsDisplayed()
        compose.onNodeWithText("CANCELAR").assertIsDisplayed()
        compose.onNodeWithText("Posición en cola", substring = true).assertDoesNotExist()
    }

    @Test fun countdownDoesNotShowTechnicalControlText() {
        compose.setContent { FortRushTheme {
            MatchmakingScreen("Mi nombre", MatchmakingStage.COUNTDOWN, countdown = 3,
                onCancel = {}, onRetry = {})
        } }
        compose.onNodeWithText("3").assertIsDisplayed()
        compose.onNodeWithText("Controles bloqueados").assertDoesNotExist()
    }

    @Test fun cooldownOverlayFollowsTheAuthoritativeState() {
        compose.mainClock.autoAdvance = false
        val state = androidx.compose.runtime.mutableStateOf(org.TheIza.fortrush.data.matchmaking.MatchGameSnapshot(
            1, "IN_MATCH", 1000, 239000,
            org.TheIza.fortrush.data.matchmaking.MatchPlayerVitals(250f, 200f),
            org.TheIza.fortrush.data.matchmaking.MatchPlayerVitals(250f, 200f),
            emptyList(), emptyList(), emptyList(), null, 1,
            mapOf("1" to mapOf("espadachin" to 60000L))))
        compose.setContent { FortRushTheme {
            BattleArenaScreen(org.TheIza.fortrush.data.matchmaking.createDebugBotMap(), 1, "Mi rival",
                gameState = state.value, isMatchActive = true,
                economy = org.TheIza.fortrush.data.matchmaking.MatchEconomySnapshot(150, 5, 0, 1000, 0))
        } }
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithTag("cardAvailability-espadachin", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(sequence = 2, troopCooldownRemainingMs = emptyMap()) }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithTag("cardAvailability-espadachin", useUnmergedTree = true).assertDoesNotExist()
    }
    @Test fun hostSeesOpponentDisconnectionWithoutBlockingItsControls() {
        compose.setContent { FortRushTheme {
            BattleArenaScreen(org.TheIza.fortrush.data.matchmaking.createDebugBotMap(), 1, "Mi rival",
                opponentReconnectDeadline = android.os.SystemClock.elapsedRealtime() + 30_000,
                isMatchActive = true, modeLabel = "Local")
        } }
        compose.onNodeWithText("Se ha perdido la conexión con el enemigo", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Local").assertDoesNotExist()
        compose.onNodeWithContentDescription("Espadachín, cuesta", substring = true).performClick()
    }
}
