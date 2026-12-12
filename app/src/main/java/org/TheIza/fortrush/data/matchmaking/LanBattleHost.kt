package org.TheIza.fortrush.data.matchmaking

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.dokar.quickjs.ModuleContent
import com.dokar.quickjs.moduleLoader
import com.dokar.quickjs.quickJs
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal const val LAN_RESUME_MS = 30_000L
private const val TICK_MS = 100L

internal fun lanFrame(type: String, matchId: String, body: JSONObject = JSONObject()): JSONObject =
    body.put("type", type).put("matchId", matchId)

internal suspend fun WebSocketSession.sendLan(message: JSONObject) {
    withTimeout(3_000) { send(message.toString()) }
}

internal fun Frame.lanJson(): JSONObject? =
    (this as? Frame.Text)?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

internal suspend fun WebSocketSession.expectLan(type: String, matchId: String, timeout: Long = LAN_RESUME_MS): JSONObject =
    withTimeout(timeout) {
        val message = incoming.receive().lanJson() ?: error("Mensaje LAN inválido")
        check(message.optString("type") == type && message.optString("matchId") == matchId) { "Se esperaba $type" }
        message
    }

private fun shallowCopy(source: JSONObject): JSONObject {
    val copy = JSONObject()
    for (key in source.keys()) copy.put(key, source.get(key))
    return copy
}

internal fun mergeLanDelta(current: JSONObject, delta: JSONObject): JSONObject? {
    val changes = delta.optJSONObject("changes") ?: return null
    val base = delta.optLong("baseSequence", -1)
    if (base != current.optLong("sequence", -2) || changes.optLong("sequence", -1) != base + 1) return null
    val updated = shallowCopy(current)
    val entityKeys = mapOf("troops" to "id", "towers" to "slotId", "projectiles" to "id")
    for (key in changes.keys()) {
        val identity = entityKeys[key]
        if (identity == null) {
            updated.put(key, changes.get(key))
            continue
        }
        val patch = changes.optJSONObject(key) ?: return null
        val entries = updated.optJSONArray(key) ?: return null
        val remove = patch.optJSONArray("remove") ?: return null
        val upsert = patch.optJSONArray("upsert") ?: return null
        val byId = linkedMapOf<String, JSONObject>()
        for (i in 0 until entries.length()) {
            val entity = entries.optJSONObject(i) ?: return null
            byId[entity.getString(identity)] = entity
        }
        for (i in 0 until remove.length()) byId.remove(remove.getString(i))
        for (i in 0 until upsert.length()) {
            val entity = upsert.optJSONObject(i) ?: return null
            byId[entity.getString(identity)] = entity
        }
        val updates = patch.optJSONArray("update")
        for (i in 0 until (updates?.length() ?: 0)) {
            val fields = updates?.optJSONObject(i) ?: return null
            val id = fields.optString(identity)
            val entity = byId[id]?.let(::shallowCopy) ?: return null
            for (field in fields.keys()) entity.put(field, fields.get(field))
            byId[id] = entity
        }
        updated.put(key, JSONArray(byId.values))
    }
    return updated
}

internal class LanBattleView(private val emit: (LanMatchmakingEvent) -> Unit) {
    private lateinit var map: MatchMap
    private lateinit var balance: MatchBalanceConfig
    private var previous: JSONObject? = null
    var finished = false
        private set

    fun prepare(data: JSONObject) {
        map = requireNotNull(data.optJSONObject("map")?.let(::parseMap)) { "Mapa LAN inválido" }
        balance = requireNotNull(data.matchBalanceConfig()) { "Balance LAN inválido" }
    }

    fun read(data: JSONObject, paused: Boolean = false): Boolean {
        val raw = data.optJSONObject("state") ?: previous?.let { mergeLanDelta(it, data) } ?: return false
        if (raw.optLong("sequence", -1) <= (previous?.optLong("sequence", -1) ?: -1)) return true
        val snapshot = raw.gameSnapshot() ?: return false
        val economy = data.economySnapshot(balance) ?: return false
        previous = raw
        finished = snapshot.result != null
        emit(LanMatchmakingEvent.Battle(map, economy, snapshot, paused))
        return true
    }

    fun receipt(message: JSONObject) {
        emit(LanMatchmakingEvent.Receipt(
            message.optString("actionId"),
            message.optString("reason").takeIf { !message.optBoolean("ok") }
        ))
    }
}

internal class LanBattleHost(
    private val context: Context,
    private val matchId: String,
    private val actions: Channel<JSONObject>,
    private val canPlay: AtomicBoolean,
    private val foreground: AtomicBoolean,
    private val hostDeck: List<String>,
    private val guestDeck: List<String>,
    private val hostLevels: Map<String, Int>,
    private val guestLevels: Map<String, Int>,
    private val emit: (LanMatchmakingEvent) -> Unit
) {
    class Link(val socket: WebSocketSession, val done: CompletableDeferred<Unit> = CompletableDeferred()) {
        val snapshots = Channel<JSONObject>(Channel.CONFLATED)
        val replies = Channel<JSONObject>(32)
        val needsFull = AtomicBoolean(true)

        fun stop() {
            snapshots.close()
            replies.close()
            done.complete(Unit)
        }
    }

    private data class RemoteAction(val link: Link?, val action: JSONObject)
    private val remote = Channel<RemoteAction>(32)
    private val active = java.util.concurrent.atomic.AtomicReference<Link?>(null)
    @Volatile private var latest: JSONObject? = null
    @Volatile private var terminal = false
    val resumeToken: String = UUID.randomUUID().toString()

    suspend fun networkLost() {
        val link = active.get() ?: return
        link.stop()
        runCatching { link.socket.close() }
    }

    suspend fun reconnect(message: JSONObject, link: Link): Boolean {
        if (message.optString("matchId") != matchId || message.optString("token") != resumeToken) return false
        val packet = latest ?: return false
        val snapshot = fullGuest(packet)
        val sequence = snapshot.getJSONObject("state").getLong("sequence")
        link.socket.sendLan(lanFrame("battle.resync", matchId, JSONObject(snapshot.toString())))
        if (snapshot.getJSONObject("state").optJSONObject("result") != null) return true
        val ack = link.socket.expectLan("battle.resynced", matchId, 3_000)
        if (ack.optLong("sequence", -1) != sequence) return false
        serveLink(link)
        return true
    }

    private fun fullGuest(packet: JSONObject): JSONObject {
        val guest = packet.getJSONObject("guest")
        if (guest.has("state")) return guest
        val state = shallowCopy(packet.getJSONObject("local").getJSONObject("state")).put("viewerPlayerNumber", 2)
        return JSONObject().put("state", state).put("economy", guest.getJSONObject("economy"))
    }

    private suspend fun serveLink(link: Link) = kotlinx.coroutines.coroutineScope {
        active.getAndSet(link)?.stop()
        emit(LanMatchmakingEvent.OpponentConnection(null))
        latest?.let { link.snapshots.trySend(it) }
        val lastAck = java.util.concurrent.atomic.AtomicLong(SystemClock.elapsedRealtime())
        val reader = launch {
            try {
                for (frame in link.socket.incoming) {
                    val msg = frame.lanJson() ?: continue
                    if (msg.optString("matchId") != matchId) continue
                    when (msg.optString("type")) {
                        "battle.pong" -> lastAck.set(SystemClock.elapsedRealtime())
                        "battle.action" -> {
                            if (!terminal && remote.trySend(RemoteAction(link, msg)).isFailure) {
                                link.replies.trySend(lanFrame("battle.receipt", matchId, JSONObject()
                                    .put("actionId", msg.optString("actionId")).put("ok", false).put("reason", "TOO_MANY_ACTIONS")))
                            }
                        }
                        "battle.snapshot.request" -> {
                            link.needsFull.set(true)
                            latest?.let { link.snapshots.trySend(it) }
                        }
                    }
                }
            } finally {
                link.stop()
            }
        }
        val heartbeat = launch {
            try {
                while (true) {
                    kotlinx.coroutines.delay(1_000)
                    check(SystemClock.elapsedRealtime() - lastAck.get() < 4_000) { "El enemigo no responde" }
                    link.replies.send(lanFrame("battle.ping", matchId))
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                Log.i("FortRushLAN", "Se perdió la respuesta del enemigo")
                link.stop()
                runCatching { link.socket.close() }
            }
        }
        var lastSentSequence = -1L
        var fullCount = 0
        var deltaCount = 0
        var bytes = 0L
        var largest = 0
        var sendNanos = 0L
        try {
            while (true) {
                val outgoing = select<JSONObject?> {
                    link.replies.onReceiveCatching { it.getOrNull() }
                    link.snapshots.onReceiveCatching { item ->
                        val frame = item.getOrNull() ?: return@onReceiveCatching null
                        val delta = frame.getJSONObject("guest")
                        val wire = if (link.needsFull.getAndSet(false) ||
                            delta.optLong("baseSequence", -2) != lastSentSequence) fullGuest(frame) else delta
                        val state = wire.optJSONObject("state")
                        val sequence = state?.getLong("sequence") ?: wire.getJSONObject("changes").getLong("sequence")
                        lastSentSequence = sequence
                        lanFrame("battle.state", matchId, shallowCopy(wire))
                    }
                } ?: break
                val serialized = outgoing.toString()
                val started = SystemClock.elapsedRealtimeNanos()
                withTimeout(1_500) { link.socket.send(serialized) }
                if (outgoing.optString("type") == "battle.state") {
                    val size = serialized.toByteArray(Charsets.UTF_8).size
                    bytes += size
                    largest = maxOf(largest, size)
                    sendNanos += SystemClock.elapsedRealtimeNanos() - started
                    if (outgoing.has("state")) fullCount++ else deltaCount++
                    if (fullCount + deltaCount >= 100) {
                        val sampleCount = fullCount + deltaCount
                        Log.i("FortRushLAN", "wire full=$fullCount delta=$deltaCount bytes=$bytes maxBytes=$largest meanSendMs=${sendNanos / sampleCount / 1_000_000.0}")
                        fullCount = 0
                        deltaCount = 0
                        bytes = 0
                        largest = 0
                        sendNanos = 0
                    }
                    if (outgoing.optJSONObject("state")?.optJSONObject("result") != null) break
                }
            }
        } finally {
            if (active.compareAndSet(link, null) && !terminal) {
                emit(LanMatchmakingEvent.OpponentConnection(SystemClock.elapsedRealtime() + LAN_RESUME_MS))
            }
            link.stop()
            reader.cancel()
            heartbeat.cancel()
        }
    }

    suspend fun run(first: Link?, counting: (Int) -> Unit, onStarted: () -> Unit) =
        kotlinx.coroutines.coroutineScope {
            val view = LanBattleView(emit)
            val results = LanResultStore(context)
            try {
                val names = listOf("match-engine.mjs", "match-balance.mjs", "shared-map.mjs", "map-v2.mjs", "lan-engine.mjs")
                val sources = names.associateWith { name ->
                    context.assets.open("lan/$name").bufferedReader().use { it.readText() }
                }
                val loader = moduleLoader {
                    normalize { _, requested -> requested.substringAfterLast('/') }
                    load { sources[it]?.let(ModuleContent::Source) }
                }
                val battleScope = this
                quickJs(moduleLoader = loader) {
                    evaluate<Unit>("globalThis.structuredClone = value => JSON.parse(JSON.stringify(value)); void 0;", filename = "compat.js")
                    val seed = UUID.randomUUID().toString()
                    val args = listOf(JSONObject.quote(matchId), JSONObject.quote(seed),
                        JSONArray(hostDeck).toString(), JSONArray(guestDeck).toString(),
                        JSONObject(hostLevels).toString(), JSONObject(guestLevels).toString()).joinToString(",")
                    val beforeMap = SystemClock.elapsedRealtimeNanos()
                    evaluate<Any?>(
                        "import { createLanEngine } from './lan-engine.mjs'; globalThis.command = createLanEngine($args); void 0;",
                        filename = "lan-main.mjs", asModule = true
                    )
                    Log.i("FortRushLAN", "QuickJS map ms=${(SystemClock.elapsedRealtimeNanos() - beforeMap) / 1_000_000.0}")
                    val transcript = JSONArray()
                    suspend fun execute(input: JSONObject): JSONObject {
                        if (first == null) transcript.put(JSONObject(input.toString()))
                        return JSONObject(evaluate<String>("JSON.stringify(command(JSON.parse(${JSONObject.quote(input.toString())})))"))
                    }
                    val setup = execute(JSONObject().put("op", "prepare"))
                    val mapMeta = setup.optJSONObject("map")?.optJSONObject("meta")
                    Log.i("FortRushLAN", "map seed=$seed shape=${mapMeta?.optString("archetype")} fallback=${mapMeta?.optBoolean("usedFallback")}")
                    view.prepare(setup)
                    val bot = if (first == null) TrainingBot(setup) else null
                    if (first != null) {
                        first.socket.sendLan(lanFrame("battle.prepare", matchId, setup.put("token", resumeToken)))
                        first.socket.expectLan("battle.loaded", matchId)
                    }
                    for (second in 3 downTo 1) {
                        first?.socket?.sendLan(lanFrame("match.countdown", matchId, JSONObject().put("seconds", second)))
                        counting(second)
                        kotlinx.coroutines.delay(1_000)
                    }
                    execute(JSONObject().put("op", "start"))
                    val started = SystemClock.elapsedRealtime()
                    var nextTick = 0L
                    var samples = 0
                    var totalNanos = 0L
                    var worstNanos = 0L
                    var announced = false
                    while (true) {
                        val now = SystemClock.elapsedRealtime() - started
                        if (now >= nextTick) {
                            val tickStart = SystemClock.elapsedRealtimeNanos()
                            val packet = execute(JSONObject().put("op", "state").put("time", now).put("full", false))
                            val nanos = SystemClock.elapsedRealtimeNanos() - tickStart
                            totalNanos += nanos
                            worstNanos = maxOf(worstNanos, nanos)
                            samples++
                            val local = packet.getJSONObject("local")
                            val state = local.getJSONObject("state")
                            val result = state.optJSONObject("result")
                            if (samples == 100 || result != null) {
                                Log.i("FortRushLAN", "QuickJS tick samples=$samples meanMs=${totalNanos / samples / 1_000_000.0} maxMs=${worstNanos / 1_000_000.0} troops=${state.getJSONArray("troops").length()} towers=${state.getJSONArray("towers").length()}")
                                samples = 0
                                totalNanos = 0
                                worstNanos = 0
                            }
                            if (result != null) {
                                terminal = true
                                if (first == null) emit(LanMatchmakingEvent.SoloFinished(JSONObject()
                                    .put("matchId", matchId).put("seed", seed).put("deck", JSONArray(hostDeck))
                                    .put("levels", JSONObject(hostLevels.filterKeys { it in hostDeck })).put("balanceVersion", setup.getJSONObject("balance").getString("version"))
                                    .put("commands", transcript)))
                                if (first != null) runCatching { results.save(matchId, state, fullGuest(packet), resumeToken) }
                                    .onFailure { Log.e("FortRushLAN", "No se guardó el resultado local", it) }
                            }
                            latest = packet
                            check(view.read(local))
                            if (!announced) {
                                announced = true
                                onStarted()
                                if (first != null) battleScope.launch {
                                    try { serveLink(first) } catch (error: Exception) {
                                        if (error is CancellationException && error !is kotlinx.coroutines.TimeoutCancellationException) throw error
                                        Log.i("FortRushLAN", "Canal del invitado cerrado; el host continúa", error)
                                    }
                                }
                            } else active.get()?.snapshots?.trySend(packet)
                            if (terminal) {
                                canPlay.set(false)
                                break
                            }
                            canPlay.set(foreground.get())
                            nextTick = (now / TICK_MS + 1) * TICK_MS
                            bot?.choose(now, packet)?.let { decision ->
                                execute(JSONObject().put("op", "action").put("time", now)
                                    .put("playerNumber", 2).put("action", decision))
                            }
                        }
                        val input = select<RemoteAction?> {
                                onTimeout((nextTick - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(1)) { null }
                                actions.onReceiveCatching { it.getOrNull()?.let { action -> RemoteAction(first, action) } }
                                remote.onReceive { it }
                        } ?: continue
                        val local = !input.action.has("matchId")
                        if ((local && !foreground.get()) || (!local && active.get() !== input.link)) continue
                        val result = execute(JSONObject().put("op", "action").put("time", SystemClock.elapsedRealtime() - started)
                            .put("playerNumber", if (local) 1 else 2).put("action", input.action))
                        result.put("actionId", input.action.optString("actionId"))
                        Log.d("FortRushLAN", "action kind=${input.action.optString("kind")} local=$local ok=${result.optBoolean("ok")} reason=${result.optString("reason")}")
                        if (local) view.receipt(result)
                        else input.link?.replies?.trySend(lanFrame("battle.receipt", matchId, result))
                    }
                    withTimeoutOrNull(2_000) { active.get()?.done?.await() }
                }
            } finally {
                canPlay.set(false)
                active.getAndSet(null)?.stop()
                first?.done?.complete(Unit)
            }
        }
}
