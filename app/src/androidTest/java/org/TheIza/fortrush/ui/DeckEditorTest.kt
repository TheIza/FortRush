package org.TheIza.fortrush.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import org.TheIza.fortrush.data.matchmaking.LocalDeckStore
import java.util.UUID
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performScrollToKey
import org.TheIza.fortrush.data.matchmaking.defaultMatchDeck
import org.TheIza.fortrush.ui.Screen.CardsScreen
import org.TheIza.fortrush.ui.Screen.BattleArenaScreen
import org.TheIza.fortrush.data.matchmaking.createDebugBotMap
import org.TheIza.fortrush.data.matchmaking.MatchPoint
import org.TheIza.fortrush.data.matchmaking.MatchTroopCard
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DeckEditorTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun completingDeckSavesItForBattleAndWhenReturningToCards() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val account = "deck-test-${UUID.randomUUID()}"
        val store = LocalDeckStore(context)
        val map = createDebugBotMap()
        compose.setContent {
            var inBattle by remember { mutableStateOf(false) }
            var savedDeck by remember { mutableStateOf(store.load(account)) }
            FortRushTheme {
                Box(Modifier.fillMaxSize()) {
                    if (inBattle) {
                        BattleArenaScreen(map, 1, "Bot", deck = savedDeck)
                    } else {
                        CardsScreen(deck = savedDeck, onSaveDeck = { updated ->
                            store.save(account, updated)
                            savedDeck = updated
                        })
                    }
                    TextButton(onClick = {
                        savedDeck = LocalDeckStore(context).load(account)
                        inBattle = !inBattle
                    }, modifier = Modifier.align(Alignment.BottomCenter)) {
                        Text(if (inBattle) "Volver a Cartas" else "Empezar entrenamiento")
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("En mazo: Espadachín").performClick()
        compose.onNodeWithText("Quitar del mazo").performClick()
        compose.onNodeWithText("En edición").assertExists()
        compose.runOnIdle { assertEquals(defaultMatchDeck, store.load(account)) }
        compose.onNodeWithTag("cardCatalogGrid").performScrollToKey("ariete")
        compose.onNodeWithContentDescription("Ariete,", substring = true).performClick()
        compose.onNodeWithText("Añadir al mazo").performClick()
        compose.onNodeWithText("Guardado").assertExists()
        compose.onNodeWithText("Empezar entrenamiento").performClick()
        compose.onNodeWithContentDescription("Ariete, cuesta", substring = true).assertExists()
        compose.onNodeWithContentDescription("Espadachín, cuesta", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Volver a Cartas").performClick()
        compose.onNodeWithContentDescription("En mazo: Ariete").assertExists()
        compose.onNodeWithContentDescription("En mazo: Espadachín").assertDoesNotExist()
        compose.runOnIdle { assertEquals(defaultMatchDeck.drop(1) + "ariete", LocalDeckStore(context).load(account)) }
    }

    @Test
    fun arenaShowsOnlyTheSelectedCards() {
        val map = createDebugBotMap()
        compose.setContent {
            FortRushTheme {
                BattleArenaScreen(map, 1, "Rival", deck = listOf("ariete", "exploradores", "frost_tower", "ballista_tower"))
            }
        }
        for (name in listOf("Ariete", "Exploradores", "Torre de escarcha", "Balista")) {
            compose.onNodeWithContentDescription("$name, cuesta", substring = true).assertExists()
        }
        compose.onNodeWithContentDescription("Espadachín, cuesta", substring = true).assertDoesNotExist()
    }

    @Test
    fun rightmostScoutsDeployWhenAHomeSlotAlsoMatchesTheTap() = deployRightmostScouts(1)

    @Test
    fun rightmostScoutsDeployOnTheRotatedBoard() = deployRightmostScouts(2)

    private fun deployRightmostScouts(player: Int) {
        var deployed: MatchTroopCard? = null
        val map = createDebugBotMap().copy(
            path = listOf(MatchPoint(0.5f, 1f), MatchPoint(0.5f, 0f)),
            pathCumulativeLengths = listOf(0f, 100f),
            pathTotalLength = 100f,
            player1Slots = listOf(MatchPoint(0.52f, 0.72f)),
            player2Slots = listOf(MatchPoint(0.48f, 0.28f)),
            slotMetadata = emptyList()
        )
        compose.setContent {
            FortRushTheme {
                BattleArenaScreen(
                    map, player, "Rival", isMatchActive = true,
                    deck = listOf("espadachin", "arrow_tower", "cannon_tower", "exploradores"),
                    onDeployTroop = { card, _ -> deployed = card; true }
                )
            }
        }
        compose.onNodeWithContentDescription("Exploradores, cuesta", substring = true)
            .performTouchInput { click(center) }
        compose.onNodeWithContentDescription("Arena aleatoria compartida", substring = true)
            .performTouchInput { click(Offset(center.x, height * 0.72f)) }
        compose.runOnIdle { assertEquals(MatchTroopCard.EXPLORADORES, deployed) }
    }
}
