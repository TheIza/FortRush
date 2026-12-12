package org.TheIza.fortrush.data.matchmaking

import android.os.SystemClock
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

internal class LanBattleGuest(
    private val matchId: String,
    private val actions: Channel<JSONObject>,
    private val canPlay: AtomicBoolean,
    private val foreground: AtomicBoolean,
    private val results: LanResultStore,
    private val emit: (LanMatchmakingEvent) -> Unit
) {
    private val view = LanBattleView(emit)
    private lateinit var token: String
    private val pending = linkedMapOf<String, JSONObject>()
    @Volatile private var activeSocket: WebSocketSession? = null

    suspend fun background() {
        withTimeoutOrNull(500) { activeSocket?.close() }
    }

    suspend fun prepare(socket: WebSocketSession, address: String, port: Int) {
        val setup = socket.expectLan("battle.prepare", matchId)
        view.prepare(setup)
        token = setup.getString("token")
        runCatching { results.rememberGuest(matchId, token, address, port) }
            .onFailure { Log.e("FortRushLAN", "No se guardó la recuperación LAN", it) }
        socket.sendLan(lanFrame("battle.loaded", matchId))
    }

    suspend fun play(socket: WebSocketSession, rejoining: Boolean = false, onResumed: () -> Unit = {}) {
        if (rejoining) {
            socket.sendLan(lanFrame("battle.resume", matchId, JSONObject().put("token", token)))
            val full = socket.expectLan("battle.resync", matchId, 3_000)
            check(view.read(full, paused = true))
            saveResult(full)
            if (view.finished) return
            socket.sendLan(lanFrame("battle.resynced", matchId,
                JSONObject().put("sequence", full.getJSONObject("state").getLong("sequence"))))
        }
        activeSocket = socket
        var awaitingFull = false
        var received = 0
        var bytes = 0L
        var parseNanos = 0L
        var largestGap = 0L
        var lastAt = 0L
        var lastRetryAt = SystemClock.elapsedRealtime()
        try {
            while (!view.finished) {
                check(foreground.get()) { "FortRush en segundo plano" }
                val (fromHost, message) = withTimeout(6_000) {
                    select<Pair<Boolean, JSONObject?>> {
                        actions.onReceive { false to it }
                        socket.incoming.onReceiveCatching { item ->
                            val frame = item.getOrNull() as? io.ktor.websocket.Frame.Text
                            bytes += frame?.data?.size ?: 0
                            val now = SystemClock.elapsedRealtime()
                            if (lastAt != 0L) largestGap = maxOf(largestGap, now - lastAt)
                            lastAt = now
                            val start = SystemClock.elapsedRealtimeNanos()
                            val parsed = frame?.lanJson()
                            parseNanos += SystemClock.elapsedRealtimeNanos() - start
                            true to parsed
                        }
                    }
                }
                if (!fromHost) {
                    if (message != null && canPlay.get()) {
                        pending[message.getString("actionId")] = message
                        socket.sendLan(lanFrame("battle.action", matchId, message))
                    }
                    continue
                }
                if (message == null) error("El anfitrión cerró la conexión")
                if (message.optString("matchId") != matchId) continue
                when (message.optString("type")) {
                    "battle.ping" -> socket.sendLan(lanFrame("battle.pong", matchId))
                    "match.countdown" -> emit(LanMatchmakingEvent.Countdown(message.getInt("seconds")))
                    "battle.receipt" -> {
                        pending.remove(message.optString("actionId"))
                        view.receipt(message)
                    }
                    "battle.state" -> {
                        if (awaitingFull && !message.has("state")) continue
                        val start = SystemClock.elapsedRealtimeNanos()
                        val applied = view.read(message)
                        parseNanos += SystemClock.elapsedRealtimeNanos() - start
                        if (++received == 100) {
                            Log.i("FortRushLAN", "guest states=$received bytes=$bytes meanDecodeMs=${parseNanos / received / 1_000_000.0} maxArrivalGapMs=$largestGap")
                            received = 0; bytes = 0; parseNanos = 0; largestGap = 0
                        }
                        if (applied) {
                            saveResult(message)
                            awaitingFull = false
                            canPlay.set(!view.finished)
                            val retryNow = SystemClock.elapsedRealtime()
                            if (retryNow - lastRetryAt >= 1_000L) {
                                // Same ID: the host replays the receipt, never repeats its effects.
                                for (action in pending.values.toList()) socket.sendLan(lanFrame("battle.action", matchId, action))
                                lastRetryAt = retryNow
                            }
                            onResumed()
                        } else {
                            awaitingFull = true
                            canPlay.set(false)
                            emit(LanMatchmakingEvent.Paused)
                            socket.sendLan(lanFrame("battle.snapshot.request", matchId))
                        }
                    }
                }
            }
        } finally {
            pending.clear()
            activeSocket = null
            canPlay.set(false)
        }
    }

    private fun saveResult(message: JSONObject) {
        if (!view.finished) return
        val state = message.optJSONObject("state") ?: return
        runCatching { results.save(matchId, state); results.forgetGuest(matchId) }
            .onFailure { Log.e("FortRushLAN", "No se guardó el resultado local", it) }
    }

    suspend fun reconnect(client: HttpClient, address: String, port: Int) {
        if (view.finished) return
        canPlay.set(false)
        while (actions.tryReceive().isSuccess) { /* Drop commands accepted before link loss. */ }
        var deadline = SystemClock.elapsedRealtime() + LAN_RESUME_MS
        emit(LanMatchmakingEvent.Reconnecting(deadline))
        while (!view.finished && SystemClock.elapsedRealtime() < deadline) {
            if (!foreground.get()) { delay(250); continue }
            val resumed = CompletableDeferred<Unit>()
            try {
                supervisorScope {
                    val link = async {
                        client.webSocket(host = address, port = port, path = "/lan") {
                            play(this, rejoining = true, onResumed = { resumed.complete(Unit) })
                        }
                    }
                    val ready = withTimeoutOrNull((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)) {
                        select<Boolean> {
                            resumed.onAwait { true }
                            link.onAwait { true }
                        }
                    }
                    if (ready == null) link.cancel() else link.await()
                }
                if (view.finished) return
            } catch (cancelled: CancellationException) {
                if (cancelled !is TimeoutCancellationException) throw cancelled
            } catch (error: Exception) {
                Log.d("FortRushLAN", "battle reconnect match=$matchId reason=${error.javaClass.simpleName}")
            }
            if (resumed.isCompleted) {
                canPlay.set(false)
                while (actions.tryReceive().isSuccess) { }
                deadline = SystemClock.elapsedRealtime() + LAN_RESUME_MS
                emit(LanMatchmakingEvent.Reconnecting(deadline))
            }
            delay(500)
        }
        if (!view.finished) emit(LanMatchmakingEvent.BattleCancelled)
    }
}
