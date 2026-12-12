package org.TheIza.fortrush

import androidx.test.platform.app.InstrumentationRegistry
import org.TheIza.fortrush.data.nickname.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class OfflineChestTest {
    @Test
    fun offlinePurchasesSurviveRestartAndAcknowledgementsDoNotDuplicateCopies() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uid = "qa-" + UUID.randomUUID()
        val initial = ProfileProgression(300, emptyMap(), 150, 5, listOf(5, 10, 15, 20),
            DailyGift("2026-12-11", 1, false, listOf(100, 150, 200, 250, 300, 350, 400)))
        try {
            val store = OfflineChestStore(context, uid)
            store.receive(initial)
            val one = UUID.randomUUID().toString()
            val two = UUID.randomUUID().toString()
            store.tickets(JSONArray().put(JSONObject().put("requestId", one)
                .put("loot", JSONArray(List(5) { "escudero" })))
                .put(JSONObject().put("requestId", two)
                    .put("loot", JSONArray(List(5) { "ariete" }))))
            val first = store.open()
            assertEquals(150, first.progression.coins)
            assertEquals(5, first.progression.cards["escudero"]?.copies)
            val restored = OfflineChestStore(context, uid)
            assertEquals(listOf(one), restored.pending())
            assertEquals(first.progression, restored.current())
            val second = restored.open()
            assertEquals(0, second.progression.coins)
            assertEquals(listOf(one, two), restored.pending())
            try {
                restored.open()
                fail("No debe gastar sin monedas")
            } catch (_: IllegalStateException) {}
            assertEquals(listOf(one, two), restored.pending())
            assertEquals(second.progression, restored.acknowledge(one, first.progression))
            assertEquals(listOf(two), restored.pending())
            assertEquals(second.progression, restored.acknowledge(one, first.progression))
            assertEquals(second.progression, restored.acknowledge(two, second.progression))
            assertTrue(restored.pending().isEmpty())
            assertEquals(second.progression, OfflineChestStore(context, uid).current())
        } finally {
            context.getSharedPreferences("fort_rush_offline_chests", 0).edit().remove(uid).commit()
        }
    }

    @Test
    fun technicalNetworkMessageIsReplacedWithGameMessage() {
        val message = progressionErrorMessage(java.io.IOException("ADMIN_ONLY_OPERATION: unreachable host"))
        assertFalse(message.contains("ADMIN"))
        assertFalse(message.contains("unreachable"))
        assertTrue(message.contains("conexión"))
    }
}
