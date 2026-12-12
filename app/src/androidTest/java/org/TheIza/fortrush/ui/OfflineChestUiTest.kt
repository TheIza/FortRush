package org.TheIza.fortrush.ui

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.TheIza.fortrush.data.nickname.*
import org.TheIza.fortrush.ui.Screen.ChestScreen
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.io.File

class OfflineChestUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun opensFromPreviouslyPreparedDataWithoutNetwork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uid = "qa-ui-" + UUID.randomUUID()
        val store = OfflineChestStore(context, uid)
        val initial = ProfileProgression(300, emptyMap(), 150, 5, listOf(5, 10, 15, 20),
            DailyGift("2026-12-11", 1, false, listOf(100, 150, 200, 250, 300, 350, 400)))
        try {
            store.receive(initial)
            store.tickets(JSONArray().put(JSONObject().put("requestId", UUID.randomUUID().toString())
                .put("loot", JSONArray(listOf("ariete", "escudero", "frost_tower", "ballista_tower", "exploradores")))))
            compose.setContent {
                var view by remember { mutableStateOf(requireNotNull(store.current())) }
                var loot by remember { mutableStateOf(emptyList<String>()) }
                FortRushTheme {
                    ChestScreen(view.coins, view.chestCost, false, loot, null) {
                        val receipt = store.open()
                        view = receipt.progression
                        loot = receipt.loot
                    }
                }
            }
            compose.onNodeWithText("Abrir · 150").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("+1").fetchSemanticsNodes().size == 5
            }
            compose.onAllNodesWithText("+1").assertCountEquals(5)
            assertEquals(150, OfflineChestStore(context, uid).current()?.coins)
            assertEquals(1, OfflineChestStore(context, uid).pending().size)
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            File(context.cacheDir, "cofre-offline-ui.png").outputStream().use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            context.getSharedPreferences("fort_rush_offline_chests", 0).edit().remove(uid).commit()
        }
    }
}
