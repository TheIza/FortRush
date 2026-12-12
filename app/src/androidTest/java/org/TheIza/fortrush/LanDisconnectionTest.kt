package org.TheIza.fortrush

import androidx.test.platform.app.InstrumentationRegistry
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.TheIza.fortrush.data.matchmaking.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class LanDisconnectionTest {
    @Test fun aSilentOpenClientTriggersTheHostNoticeAndHostCanStillDeploy() = runBlocking<Unit> {
        val events = Channel<LanMatchmakingEvent>(Channel.UNLIMITED)
        val actions = Channel<JSONObject>(32)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val host = LanBattleHost(context, "heartbeat-qa", actions, AtomicBoolean(), AtomicBoolean(true),
            defaultMatchDeck, defaultMatchDeck, emptyMap(), emptyMap()) { events.trySend(it) }
        var hostJob: Job? = null
        val server = embeddedServer(io.ktor.server.cio.CIO, host = "127.0.0.1", port = 39474) {
            install(io.ktor.server.websocket.WebSockets)
            routing { webSocket("/lan") {
                val link = LanBattleHost.Link(this)
                hostJob = this@runBlocking.launch(Dispatchers.Default) { host.run(link, {}, {}) }
                link.done.await()
            } }
        }
        val client = HttpClient(CIO) { install(WebSockets) }
        var guest: Job? = null
        suspend fun next(predicate: (LanMatchmakingEvent) -> Boolean): LanMatchmakingEvent = withTimeout(20_000) {
            while (true) { val item = events.receive(); if (predicate(item)) return@withTimeout item }
            error("Sin evento")
        }
        try {
            server.startSuspend(false)
            guest = launch(Dispatchers.Default) {
                runCatching { client.webSocket(host = "127.0.0.1", port = 39474, path = "/lan") {
                    expectLan("battle.prepare", "heartbeat-qa")
                    sendLan(lanFrame("battle.loaded", "heartbeat-qa"))
                    // Keep the socket open and read traffic, but simulate a client that stops answering.
                    for (ignored in incoming) { }
                } }
            }
            val initial = next { it is LanMatchmakingEvent.Battle } as LanMatchmakingEvent.Battle
            val disconnected = next { it is LanMatchmakingEvent.OpponentConnection && it.deadlineMs != null }
            assertNotNull(disconnected)
            actions.send(JSONObject().put("kind", "deploy").put("card", "espadachin")
                .put("position", initial.map.pathTotalLength * .1f).put("actionId", "host-after-drop"))
            val receipt = next { it is LanMatchmakingEvent.Receipt && it.actionId == "host-after-drop" } as LanMatchmakingEvent.Receipt
            assertNull(receipt.reason)
            val progressed = next { it is LanMatchmakingEvent.Battle && it.snapshot.troops.isNotEmpty() } as LanMatchmakingEvent.Battle
            assertTrue(progressed.snapshot.elapsedMatchMs > initial.snapshot.elapsedMatchMs)
            assertTrue(progressed.economy.coinsSpent >= 45)
        } finally {
            hostJob?.cancelAndJoin(); guest?.cancelAndJoin()
            client.close(); server.stop(0, 1000)
        }
    }

    @Test fun reconnectReceivesCurrentStateAndDiscardsOldClientActions() = runBlocking<Unit> {
        val hostEvents = Channel<LanMatchmakingEvent>(Channel.UNLIMITED)
        val guestEvents = Channel<LanMatchmakingEvent>(Channel.UNLIMITED)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val hostActions = Channel<JSONObject>(32)
        val guestActions = Channel<JSONObject>(32)
        val ready = AtomicBoolean(false)
        val host = LanBattleHost(context, "resume-qa", hostActions, AtomicBoolean(), AtomicBoolean(true),
            defaultMatchDeck, defaultMatchDeck, emptyMap(), emptyMap()) { hostEvents.trySend(it) }
        var hostJob: Job? = null
        val server = embeddedServer(io.ktor.server.cio.CIO, host = "127.0.0.1", port = 39475) {
            install(io.ktor.server.websocket.WebSockets)
            routing { webSocket("/lan") {
                val message = incoming.receive().lanJson()!!
                val link = LanBattleHost.Link(this)
                if (message.optString("type") == "test.begin") {
                    hostJob = this@runBlocking.launch(Dispatchers.Default) { host.run(link, {}, {}) }
                    link.done.await()
                } else host.reconnect(message, link)
            } }
        }
        val client = HttpClient(CIO) { install(WebSockets) }
        val guest = LanBattleGuest("resume-qa", guestActions, ready, AtomicBoolean(true), LanResultStore(context)) { guestEvents.trySend(it) }
        var session: Job? = null
        suspend fun next(channel: Channel<LanMatchmakingEvent>, predicate: (LanMatchmakingEvent) -> Boolean): LanMatchmakingEvent = withTimeout(20_000) {
            while (true) { val item = channel.receive(); if (predicate(item)) return@withTimeout item }
            error("Sin evento")
        }
        try {
            server.startSuspend(false)
            session = launch(Dispatchers.Default) {
                runCatching { client.webSocket(host = "127.0.0.1", port = 39475, path = "/lan") {
                    sendLan(lanFrame("test.begin", "resume-qa"))
                    guest.prepare(this, "127.0.0.1", 39475)
                    guest.play(this)
                } }
                currentCoroutineContext().ensureActive()
                delay(1200)
                guest.reconnect(client, "127.0.0.1", 39475)
            }
            val initial = next(guestEvents) { it is LanMatchmakingEvent.Battle } as LanMatchmakingEvent.Battle
            guest.background()
            next(hostEvents) { it is LanMatchmakingEvent.OpponentConnection && it.deadlineMs != null }
            guestActions.send(JSONObject().put("kind", "deploy").put("card", "espadachin")
                .put("position", initial.map.pathTotalLength * .8f).put("actionId", "stale-do-not-execute"))
            hostActions.send(JSONObject().put("kind", "deploy").put("card", "espadachin")
                .put("position", initial.map.pathTotalLength * .2f).put("actionId", "host-during-gap"))
            next(hostEvents) { it is LanMatchmakingEvent.Receipt && it.actionId == "host-during-gap" }
            next(guestEvents) { it is LanMatchmakingEvent.Reconnecting }
            val resumed = next(guestEvents) { it is LanMatchmakingEvent.Battle && !it.paused && it.snapshot.elapsedMatchMs > initial.snapshot.elapsedMatchMs + 500 } as LanMatchmakingEvent.Battle
            assertTrue(resumed.snapshot.troops.any { it.ownerPlayerNumber == 1 })
            assertEquals(0, resumed.economy.coinsSpent)
            assertFalse(resumed.snapshot.troops.any { it.ownerPlayerNumber == 2 })
            next(hostEvents) { it is LanMatchmakingEvent.OpponentConnection && it.deadlineMs == null }
        } finally {
            session?.cancelAndJoin(); hostJob?.cancelAndJoin()
            client.close(); server.stop(0, 1000)
        }
    }

}
