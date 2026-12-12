package org.TheIza.fortrush

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.TheIza.fortrush.data.matchmaking.LanMatchmakingEvent
import org.TheIza.fortrush.data.matchmaking.LanTrainingSession
import org.TheIza.fortrush.data.matchmaking.MatchTowerCard
import org.TheIza.fortrush.data.matchmaking.MatchTroopCard
import org.TheIza.fortrush.data.matchmaking.defaultMatchDeck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.TheIza.fortrush.data.matchmaking.TrainingBot
import org.TheIza.fortrush.data.matchmaking.trainingMatchDeck
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanTrainingSessionTest {
    @Test
    fun bothSidesPlayThroughQuickJsAndThePlayerCanSurrender() = runBlocking {
        val events = Channel<LanMatchmakingEvent>(Channel.UNLIMITED)
        val deck = defaultMatchDeck.drop(1) + MatchTroopCard.EXPLORADORES.wireId
        val session = LanTrainingSession(InstrumentationRegistry.getInstrumentation().targetContext, this, deck,
            mapOf(MatchTroopCard.EXPLORADORES.wireId to 2)) {
            events.trySend(it)
        }
        var recorded: JSONObject? = null
        suspend fun awaitBattle(matches: (LanMatchmakingEvent.Battle) -> Boolean): LanMatchmakingEvent.Battle =
            withTimeout(20_000) {
                while (true) {
                    when (val event = events.receive()) {
                        is LanMatchmakingEvent.Battle -> if (matches(event)) return@withTimeout event
                        is LanMatchmakingEvent.SoloFinished -> recorded = event.proof
                        is LanMatchmakingEvent.Failure -> error(event.message)
                        else -> Unit
                    }
                }
                error("No se recibió el estado")
            }

        try {
            session.start()
            val initial = awaitBattle { it.snapshot.phase == "IN_MATCH" }
            for (vitals in listOf(initial.snapshot.player1, initial.snapshot.player2)) {
                assertEquals(250f, vitals.wallHealth, 0f)
                assertEquals(200f, vitals.castleHealth, 0f)
            }
            assertEquals(250f, initial.economy.balance?.wallHealth ?: 0f, 0f)
            assertEquals(200f, initial.economy.balance?.castleHealth ?: 0f, 0f)
            val bot = TrainingBot(initial.map, requireNotNull(initial.economy.balance), trainingMatchDeck)
            fun decide(time: Long, coins: Int) = bot.choose(time, JSONObject()
                .put("local", JSONObject().put("state", JSONObject()
                    .put("phase", "IN_MATCH").put("towers", JSONArray())))
                .put("guest", JSONObject().put("economy", JSONObject().put("coins", coins))))
            assertEquals("exploradores", decide(1500L, 150)?.getString("card"))
            assertNull(decide(5500L, 39))
            val fallback = requireNotNull(decide(9500L, 50))
            assertEquals("training-1", fallback.getString("actionId"))
            assertEquals("deploy", fallback.getString("kind"))
            assertEquals("exploradores", fallback.getString("card"))
            assertEquals("exploradores", decide(13500L, 50)?.getString("card"))
            assertEquals("ariete", decide(17500L, 75)?.getString("card"))
            assertEquals("build", decide(21500L, 110)?.getString("kind"))
            val opened = awaitBattle { event -> event.snapshot.troops.any { it.ownerPlayerNumber == 2 } }
            val slot = opened.map.slotMetadata.first { it.ownerPlayerNumber == 1 }
            assertNotNull(session.action("build", MatchTowerCard.ARROW_TOWER.wireId, slotId = slot.id))
            assertNotNull(session.action("deploy", MatchTroopCard.EXPLORADORES.wireId, position = opened.map.pathTotalLength * .45f))
            val deployed = awaitBattle { event -> event.snapshot.troops.any {
                it.ownerPlayerNumber == 1 && it.card == MatchTroopCard.EXPLORADORES.wireId
            } }
            val scouts = deployed.snapshot.troops.filter { it.card == MatchTroopCard.EXPLORADORES.wireId }
            assertEquals(41f, scouts.first { it.ownerPlayerNumber == 1 }.maxHealth, 0f)
            scouts.firstOrNull { it.ownerPlayerNumber == 2 }?.let { assertEquals(38f, it.maxHealth, 0f) }
            awaitBattle { event -> event.snapshot.towers.any { it.ownerPlayerNumber == 2 } &&
                event.snapshot.towers.any { it.ownerPlayerNumber == 1 } }
            assertNotNull(session.action("sell", slotId = slot.id))
            awaitBattle { event -> event.snapshot.towers.none { it.slotId == slot.id } }
            val attack = awaitBattle { event -> event.snapshot.troops.any { troop ->
                troop.lastAttackAtElapsedMs?.let { it in 1..event.snapshot.elapsedMatchMs } == true
            } }
            assertTrue(attack.snapshot.troops.any { it.lastAttackAtElapsedMs != null })
            assertNotNull(session.action("surrender"))
            val finished = awaitBattle { it.snapshot.result != null }
            assertEquals("SURRENDER", finished.snapshot.result?.reason)
            assertEquals(2, finished.snapshot.result?.winnerPlayerNumber)
            assertNotNull(recorded)
            java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "solo-quickjs-proof.json").writeText(requireNotNull(recorded).toString())
        } finally {
            session.close()
        }
    }
}
