package org.TheIza.fortrush.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.TheIza.fortrush.data.nickname.CardProgress
import org.TheIza.fortrush.data.nickname.DailyGift
import org.TheIza.fortrush.ui.Screen.CardsScreen
import org.TheIza.fortrush.ui.Screen.ChestScreen
import org.TheIza.fortrush.ui.Screen.DailyGiftDialog
import org.TheIza.fortrush.ui.components.FortRushBottomBar
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProgressionUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun giftPanelShowsSevenDaysAndClaimsTheCurrentAmount() {
        var claims = 0
        val gift = DailyGift("2026-12-11", 4, true, listOf(100, 150, 200, 250, 300, 350, 400))
        compose.setContent {
            FortRushTheme { DailyGiftDialog(gift, false, null, onClaim = { claims++ }, onDismiss = {}) }
        }
        compose.onNodeWithText("Día 1").assertExists()
        compose.onNodeWithText("Día 7").assertExists()
        compose.onNodeWithText("Reclamar 250 monedas").performClick()
        compose.runOnIdle { assertEquals(1, claims) }
    }

    @Test
    fun chestPriceIsVisibleAndFiveCopiesAppearAfterOpening() {
        val loot = mutableStateOf(emptyList<String>())
        compose.setContent {
            FortRushTheme {
                ChestScreen(150, 150, false, loot.value, null) {
                    loot.value = listOf("ariete", "ariete", "escudero", "frost_tower", "ballista_tower")
                }
            }
        }
        val openButton = compose.onNodeWithText("Abrir · 150")
        val rewardCount = compose.onNodeWithText("×5 cartas")
        assertTrue(rewardCount.fetchSemanticsNode().boundsInRoot.top > openButton.fetchSemanticsNode().boundsInRoot.bottom)
        openButton.performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("+1").fetchSemanticsNodes().size == 5 }
        compose.onAllNodesWithText("+1").assertCountEquals(5)
        compose.onNodeWithText("Las copias se acumulan en Cartas.").assertDoesNotExist()
    }

    @Test
    fun chestIsTheFirstTab() {
        compose.setContent {
            FortRushTheme { FortRushBottomBar(MainDestination.HOME, onSelected = {}) }
        }
        fun position(label: String) = compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.left
        val chest = position("Cofre")
        for (tab in listOf("Cartas", "Inicio", "Perfil")) assertTrue(chest < position(tab))
    }

    @Test
    fun aCardShowsItsCopyProgressAndIncreasedStats() {
        var upgrade: Pair<String, Int>? = null
        compose.setContent {
            FortRushTheme {
                CardsScreen(progress = mapOf("escudero" to CardProgress(10, 2)), onUpgrade = { card, copies ->
                    upgrade = card to copies
                })
            }
        }
        compose.onNodeWithText("Nivel 2 · 10/10").assertExists()
        compose.onNodeWithContentDescription("Escudero,", substring = true).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("+11").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("110 por unidad").assertExists()
        compose.onNodeWithText("Mejorar · 10 copias").performClick()
        compose.runOnIdle { assertEquals("escudero" to 10, upgrade) }
    }

    @Test
    fun consecutiveOpeningsReplayEvenWhenTheLootIsIdentical() {
        compose.mainClock.autoAdvance = false
        val loot = mutableStateOf(emptyList<String>())
        val openingId = mutableStateOf(0L)
        compose.setContent {
            FortRushTheme {
                ChestScreen(300, 150, false, loot.value, null, openingId.value) {
                    loot.value = List(5) { "ariete" }
                    openingId.value++
                }
            }
        }
        compose.onNodeWithText("Abrir · 150").performClick()
        compose.mainClock.advanceTimeBy(1100)
        compose.onAllNodesWithText("+1").assertCountEquals(5)
        compose.onNodeWithText("Abrir · 150").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onAllNodesWithText("+1").assertCountEquals(0)
        compose.mainClock.advanceTimeBy(1100)
        compose.onAllNodesWithText("+1").assertCountEquals(5)
    }
}
