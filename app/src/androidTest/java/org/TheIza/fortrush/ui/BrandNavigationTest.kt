package org.TheIza.fortrush.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.TheIza.fortrush.ui.Screen.WelcomeScreen
import org.TheIza.fortrush.ui.Screen.HomeScreen
import org.TheIza.fortrush.ui.Screen.MatchmakingScreen
import org.TheIza.fortrush.ui.Screen.MatchmakingStage
import org.TheIza.fortrush.ui.components.FortRushBottomBar
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BrandNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun welcomeGoogleButtonInvokesTheSignInAction() {
        var requests = 0
        compose.setContent {
            FortRushTheme { WelcomeScreen(onGoogleSignInClick = { requests++ }) }
        }
        compose.onNodeWithContentDescription("Iniciar sesión con Google").assertIsDisplayed()
        compose.onNodeWithContentDescription("Iniciar sesión con Google").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun navigationMarksTheActiveTab() {
        compose.setContent {
            var selected by remember { mutableStateOf(MainDestination.HOME) }
            FortRushTheme { FortRushBottomBar(selected, onSelected = { selected = it }) }
        }
        compose.onNodeWithContentDescription("Inicio").assertIsSelected()
        for (tab in listOf("Cartas", "Perfil", "Inicio")) {
            compose.onNodeWithContentDescription(tab).performClick().assertIsSelected()
        }
    }

    @Test fun onlineIsTheInitialMode() {
        compose.setContent { FortRushTheme { HomeScreen(userName = "Jugador") } }
        compose.onNodeWithContentDescription("Online").assertIsOn()
        compose.onNodeWithText("Online · Por Internet").assertIsDisplayed()
    }
    @Test
    fun homeSwitchShowsWhichModePlayWillUseAndTrainingStaysSeparate() {
        val choices = mutableListOf<String>()
        compose.setContent {
            var online by remember { mutableStateOf(false) }
            FortRushTheme {
                HomeScreen(
                    userName = "Jugador",
                    onlineEnabled = online,
                    onOnlineChanged = { online = it },
                    onAttackClick = { choices.add(if (online) "online" else "local") },
                    onTrainingClick = { choices.add("training") }
                )
            }
        }
        val switch = compose.onNodeWithContentDescription("Online")
        switch.assertIsOff()
        compose.onNodeWithText("Local · En la misma red Wi-Fi").assertIsDisplayed()
        compose.onNodeWithContentDescription("Jugar").performClick()
        switch.performClick()
        switch.assertIsOn()
        compose.onNodeWithText("Online · Por Internet").assertIsDisplayed()
        compose.onNodeWithContentDescription("Jugar").performClick()
        compose.onNodeWithContentDescription("Modo solitario").performClick()
        switch.performClick()
        switch.assertIsOff()
        compose.runOnIdle { assertEquals(listOf("local", "online", "training"), choices) }
    }

    @Test
    fun onlineSearchHidesTechnicalQueuePosition() {
        compose.setContent {
            FortRushTheme {
                MatchmakingScreen(
                    nickname = "Jugador",
                    stage = MatchmakingStage.SEARCHING,
                    queuePosition = 2,
                    online = true,
                    onCancel = {},
                    onRetry = {}
                )
            }
        }
        compose.onNodeWithText("MODO ONLINE").assertIsDisplayed()
        compose.onNodeWithText("Posición en cola: 2").assertDoesNotExist()
    }
}
