package org.TheIza.fortrush.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import org.TheIza.fortrush.data.matchmaking.MatchGameResult
import org.TheIza.fortrush.data.matchmaking.MatchPoint
import org.TheIza.fortrush.data.matchmaking.createDebugBotMap
import org.TheIza.fortrush.ui.Screen.ArenaTowerKind
import org.TheIza.fortrush.ui.Screen.ArenaTowerPlacement
import org.TheIza.fortrush.ui.Screen.BattleArenaScreen
import org.TheIza.fortrush.ui.Screen.arenaTowerDrawOrder
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ArenaDestroyTowerTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun towerActionClosesOnOutsideTapAndStillSellsOnOnePress() {
        val own = MatchPoint(0.7f, 0.66f)
        val map = createDebugBotMap().copy(player1Slots = listOf(own))
        val actions = mutableListOf<String>()
        compose.setContent {
            FortRushTheme {
                BattleArenaScreen(
                    map, 1, "Rival", isMatchActive = true,
                    towerPlacements = listOf(ArenaTowerPlacement(1, 0, ArenaTowerKind.ARROW, "player1-0")),
                    onSellTower = { actions.add(it); true }
                )
            }
        }
        compose.onNodeWithText("Destruir").assertDoesNotExist()
        fun tapMap(point: MatchPoint) {
            compose.onNodeWithContentDescription("Arena aleatoria compartida", substring = true)
                .performTouchInput {
                    val boardWidth = minOf(width.toFloat(), height * 9f / 16f)
                    click(Offset((width - boardWidth) / 2f + point.x * boardWidth, point.y * height))
                }
        }

        for (outside in listOf(map.path.first(), MatchPoint(0.12f, 0.66f))) {
            tapMap(own)
            compose.onNodeWithText("Destruir").assertExists()
            tapMap(outside)
            compose.onNodeWithText("Destruir").assertDoesNotExist()
        }
        compose.runOnIdle { assertEquals(emptyList<String>(), actions) }
        tapMap(own)
        compose.onNodeWithText("Destruir").performClick()
        compose.runOnIdle { assertEquals(listOf("player1-0"), actions) }
        compose.onNodeWithText("Destruir").assertDoesNotExist()
        compose.onNodeWithText("Vender torre").assertDoesNotExist()
    }

    @Test
    fun towerCentersFollowTheirSlotsAndForegroundReversesForTheOtherPlayer() {
        val top = MatchPoint(0.35f, 0.41f)
        val bottom = MatchPoint(0.35f, 0.49f)
        val map = createDebugBotMap().copy(player1Slots = listOf(bottom), player2Slots = listOf(top))
        val near = ArenaTowerPlacement(1, 0, ArenaTowerKind.ARROW, "near")
        val far = ArenaTowerPlacement(2, 0, ArenaTowerKind.FROST, "far")
        val placements = listOf(near, far)
        assertEquals(listOf(far to top, near to bottom), arenaTowerDrawOrder(map, placements, 1))
        assertEquals(
            listOf(near to MatchPoint(1f - bottom.x, 1f - bottom.y), far to MatchPoint(1f - top.x, 1f - top.y)),
            arenaTowerDrawOrder(map, placements, 2)
        )
    }

    @Test
    fun resultShowsEachCastleOnItsOwnLineFromTheViewersPerspective() {
        val result = mutableStateOf(MatchGameResult(2, "SURRENDER", 12_000, 0f, 50f, 27f, 193f))
        val map = createDebugBotMap()
        compose.setContent {
            FortRushTheme {
                BattleArenaScreen(
                    map, 2, "Enemigo bot", matchResult = result.value,
                    rewardsEnabled = false, modeLabel = "Modo solitario"
                )
            }
        }
        compose.onNodeWithText("Victoria").assertExists()
        compose.onNodeWithText("Tu muro: 50").assertExists()
        compose.onNodeWithText("Muro enemigo: 0").assertExists()
        val own = compose.onNodeWithText("Tu castillo: 193").fetchSemanticsNode().boundsInRoot
        val rival = compose.onNodeWithText("Castillo enemigo: 27").fetchSemanticsNode().boundsInRoot
        assertTrue(rival.top >= own.bottom)
        compose.runOnIdle { result.value = result.value.copy(winnerPlayerNumber = 1) }
        compose.onNodeWithText("Derrota").assertExists()
        compose.runOnIdle { result.value = result.value.copy(winnerPlayerNumber = null) }
        compose.onNodeWithText("Empate").assertExists()
    }
}
