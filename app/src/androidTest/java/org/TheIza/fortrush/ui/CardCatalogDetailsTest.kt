package org.TheIza.fortrush.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.TheIza.fortrush.ui.Screen.CardsScreen
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Rule
import org.junit.Test

class CardCatalogDetailsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun eachCardOpensAndShowsItsPackagedBattleStats() {
        compose.setContent { FortRushTheme { CardsScreen() } }
        val expectedStats = mapOf(
            "Escudero" to "Reduce un 30 % el daño de cada flecha.",
            "Espadachín" to "60 por unidad",
            "Torre de flechas" to "8 cada 0,7 s",
            "Torre de cañón" to "Daño de área. Radio del 10 % de su alcance."
        )
        expectedStats.forEach { (name, expected) ->
            compose.onNodeWithContentDescription("$name,", substring = true).performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Fuerte contra").assertExists()
            compose.onNodeWithText("Cerrar").performClick()
            compose.onNodeWithText("Fuerte contra").assertDoesNotExist()
        }
    }
}
