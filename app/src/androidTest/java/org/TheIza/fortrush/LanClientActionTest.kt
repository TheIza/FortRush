package org.TheIza.fortrush

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.engine.embeddedServer
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.websocket.webSocket
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.TheIza.fortrush.data.matchmaking.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

/** Real Android Ktor sockets and QuickJS, without NSD or an emulator network workaround. */
@RunWith(AndroidJUnit4::class)
class LanClientActionTest {
    @Test
    fun clientReceivesReceiptsCanDeployAgainAndDuplicatesDoNotCharge() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val events = Channel<LanMatchmakingEvent>(Channel.UNLIMITED)
        val remoteActions = Channel<JSONObject>(32)
        val hostActions = Channel<JSONObject>(32)
        val ready = AtomicBoolean(false)
        val foreground = AtomicBoolean(true)
        val host = LanBattleHost(context, "loopback-regression", hostActions, AtomicBoolean(false), foreground,
            defaultMatchDeck, defaultMatchDeck, emptyMap(), emptyMap()) { }
        val server = embeddedServer(io.ktor.server.cio.CIO, host = "127.0.0.1", port = 39473) {
            install(io.ktor.server.websocket.WebSockets)
            routing { webSocket("/lan") { host.run(LanBattleHost.Link(this), {}, {}) } }
        }
        val client = HttpClient(CIO) { install(WebSockets) }
        var link: Job? = null
        suspend fun awaitEvent(matches: (LanMatchmakingEvent) -> Boolean): LanMatchmakingEvent = withTimeout(25_000) {
            while (true) {
                val next = events.receive()
                if (matches(next)) return@withTimeout next
            }
            error("No llegó el evento")
        }
        try {
            server.startSuspend(wait = false)
            link = launch(Dispatchers.Default) {
                client.webSocket(host = "127.0.0.1", port = 39473, path = "/lan") {
                    val guest = LanBattleGuest("loopback-regression", remoteActions, ready, foreground, LanResultStore(context)) { events.trySend(it) }
                    guest.prepare(this, "127.0.0.1", 39473)
                    guest.play(this)
                }
            }
            val initial = awaitEvent { it is LanMatchmakingEvent.Battle } as LanMatchmakingEvent.Battle
            fun command(id: String) = JSONObject().put("kind", "deploy").put("card", "espadachin")
                .put("actionId", id).put("position", initial.map.pathTotalLength * .75f)
            remoteActions.send(command("guest-first"))
            val receipt = awaitEvent { it is LanMatchmakingEvent.Receipt && it.actionId == "guest-first" } as LanMatchmakingEvent.Receipt
            assertNull(receipt.reason)
            val deployed = awaitEvent { it is LanMatchmakingEvent.Battle && it.snapshot.troops.any { t -> t.ownerPlayerNumber == 2 } } as LanMatchmakingEvent.Battle
            assertEquals(45, deployed.economy.coinsSpent)
            assertTrue(deployed.snapshot.troopCooldownRemainingMs["2"]?.get("espadachin") ?: 0L > 0L)
            remoteActions.send(command("guest-first"))
            awaitEvent { it is LanMatchmakingEvent.Receipt && it.actionId == "guest-first" }
            delay(3_100)
            remoteActions.send(command("guest-second"))
            val second = awaitEvent { it is LanMatchmakingEvent.Receipt && it.actionId == "guest-second" } as LanMatchmakingEvent.Receipt
            assertNull(second.reason)
            val twice = awaitEvent { it is LanMatchmakingEvent.Battle && it.economy.coinsSpent == 90 } as LanMatchmakingEvent.Battle
            assertEquals(90, twice.economy.coinsSpent)
            remoteActions.send(JSONObject().put("kind", "surrender").put("actionId", "guest-surrender"))
            val end = awaitEvent { it is LanMatchmakingEvent.Battle && it.snapshot.result != null } as LanMatchmakingEvent.Battle
            assertEquals(1, end.snapshot.result?.winnerPlayerNumber)
        } finally {
            link?.cancelAndJoin()
            client.close()
            server.stop(0, 1000)
        }
    }
}
