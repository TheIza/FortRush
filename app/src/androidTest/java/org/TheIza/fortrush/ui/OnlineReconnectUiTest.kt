package org.TheIza.fortrush.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.TheIza.fortrush.data.matchmaking.MatchGameResult
import org.TheIza.fortrush.data.matchmaking.createDebugBotMap
import org.TheIza.fortrush.ui.Screen.BattleArenaScreen
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Rule
import org.junit.Test

class OnlineReconnectUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsOnlineRecoveryThenReturnsToArena() {
        val offline = mutableStateOf(true)
        val map = createDebugBotMap()
        compose.setContent {
            FortRushTheme {
                BattleArenaScreen(
                    map, 1, "Rival", lanPaused = offline.value,
                    reconnectDeadline = 1L, onlineReconnect = true
                )
            }
        }
        val status = compose.onNodeWithText("Comprobando el resultado con el servidor…")
        status.assertIsDisplayed()
        compose.runOnIdle { offline.value = false }
        status.assertDoesNotExist()
        compose.onNodeWithText("Rival").assertIsDisplayed()
    }

    @Test
    fun aDoubleTimeoutIsShownAsCancellationWithoutPendingRewards() {
        val map = createDebugBotMap()
        val result = MatchGameResult(null, "BOTH_DISCONNECTED", 30_000, 250f, 250f, 200f, 200f)
        compose.setContent {
            FortRushTheme {
                BattleArenaScreen(map, 1, "Rival", matchResult = result, onlineReconnect = true)
            }
        }
        compose.onNodeWithText("Partida cancelada").assertIsDisplayed()
        compose.onNodeWithText("Ambos jugadores perdieron la conexión.").assertIsDisplayed()
        compose.onNodeWithText("Guardando la recompensa en tu perfil…").assertDoesNotExist()
    }
}
