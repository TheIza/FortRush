package org.TheIza.fortrush.data.matchmaking

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.cio.CIO as ServerCIO
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket as serverWebSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.TheIza.fortrush.BuildConfig
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

internal sealed interface LanMatchmakingEvent {
    data class Searching(val elapsedSeconds: Long, val networkAvailable: Boolean, val incompatiblePeerSeen: Boolean) : LanMatchmakingEvent
    data class Matched(val matchId: String, val opponentNickname: String, val playerNumber: Int) : LanMatchmakingEvent
    data class Countdown(val seconds: Int) : LanMatchmakingEvent
    data class Battle(val map: MatchMap, val economy: MatchEconomySnapshot, val snapshot: MatchGameSnapshot, val paused: Boolean, val receivedAtMs: Long = android.os.SystemClock.elapsedRealtime()) : LanMatchmakingEvent
    data class Receipt(val actionId: String, val reason: String?) : LanMatchmakingEvent
    data class OpponentConnection(val deadlineMs: Long?) : LanMatchmakingEvent
    data class SoloFinished(val proof: JSONObject) : LanMatchmakingEvent
    data object Paused : LanMatchmakingEvent
    data class Reconnecting(val deadlineMs: Long) : LanMatchmakingEvent
    data object BattleCancelled : LanMatchmakingEvent
    data class Failure(val message: String) : LanMatchmakingEvent
    data object Cancelled : LanMatchmakingEvent
}

/** Foreground LAN matchmaking. Cloudflare/Firebase are intentionally not used by this class. */
internal class LanMatchmakingRepository(
    context: Context,
    private val firebaseUid: String,
    nickname: String,
    private val deck: List<String> = defaultMatchDeck,
    private val cardLevels: Map<String, Int> = emptyMap(),
    private val targetAccountKey: String? = null,
    private val onEvent: (LanMatchmakingEvent) -> Unit
) {
    private val friendTag = targetAccountKey?.let { lanFriendTag(lanAccountKey(firebaseUid), it) }
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val identity = LanPlayerIdentity(
        playerId = newLanPlayerId(),
        accountKey = lanAccountKey(firebaseUid),
        nickname = nickname.take(32),
        protocolVersion = LAN_MATCH_PROTOCOL_VERSION,
        appVersion = BuildConfig.VERSION_NAME
    )
    private val reservationBook = LanReservationBook(identity)
    private val client = HttpClient(CIO) {
        install(ClientWebSockets) { maxFrameSize = MAX_FRAME_SIZE }
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECTION_TIMEOUT_MS
        }
    }
    private val actions = kotlinx.coroutines.channels.Channel<JSONObject>(32)
    private val canPlay = AtomicBoolean(false)
    private val foreground = AtomicBoolean(true)
    @Volatile private var activeGuest: LanBattleGuest? = null
    @Volatile private var activeBattle: LanBattleHost? = null

    fun foregroundChanged(visible: Boolean) {
        foreground.set(visible)
        if (visible || closed) return
        if (!prepared.get()) {
            emit(LanMatchmakingEvent.Cancelled)
            close()
        } else {
            canPlay.set(false)
            scope.launch {
                activeGuest?.background()
            }
        }
    }

    fun battleAction(kind: String, card: String? = null, slotId: String? = null, position: Float? = null): String? {
        if (!canPlay.get()) return null
        val id = UUID.randomUUID().toString()
        val action = JSONObject().put("type", "battle.action").put("kind", kind).put("actionId", id)
            .put("card", card).put("slotId", slotId).put("position", position)
        return id.takeIf { actions.trySend(action).isSuccess }
    }

    private val guestAttemptActive = AtomicBoolean(false)
    private val queueActive = AtomicBoolean(false)
    private val matched = AtomicBoolean(false)
    private val prepared = AtomicBoolean(false)
    private val incompatiblePeerSeen = AtomicBoolean(false)
    private var server: EmbeddedServer<*, *>? = null
    @Volatile private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val lanNetworks = java.util.concurrent.ConcurrentHashMap.newKeySet<Network>()
    private var guestJob: Job? = null
    private var queueStartedAt = 0L
    @Volatile private var lanNetworkAvailable = false
    @Volatile private var closed = false
    private val discovered = java.util.concurrent.ConcurrentHashMap<String, NsdServiceInfo>()
    private val resolving = AtomicBoolean(false)
    private val resultQueries = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var candidateIndex = 0
    private val sessionGate = Any()

    private fun trace(message: String) {
        if (BuildConfig.DEBUG) Log.i("FortRushLAN", "id=${identity.playerId.take(8)} $message")
    }

    private fun failure(step: String, exception: Throwable) {
        if (BuildConfig.DEBUG) Log.w("FortRushLAN", "id=${identity.playerId.take(8)} $step", exception)
    }

    fun start() {
        if (!queueActive.compareAndSet(false, true)) return
        queueStartedAt = android.os.SystemClock.elapsedRealtime()
        scope.launch {
            try {
                startHostServer()
                registerNetworkCallback()
                lanNetworkAvailable = hasLanNetwork()
                startNsd()
                while (isActive && queueActive.get()) {
                    val elapsed = (android.os.SystemClock.elapsedRealtime() - queueStartedAt) / 1_000L
                    if (!matched.get()) emit(LanMatchmakingEvent.Searching(elapsed, lanNetworkAvailable, incompatiblePeerSeen.get()))
                    if (!matched.get()) resolveNextCandidate()
                    delay(1_000)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failure("startup", error)
                if (queueActive.get()) emit(LanMatchmakingEvent.Failure(error.message ?: "No se pudo iniciar la búsqueda en la red local."))
                close()
            }
        }
    }

    /** The button is only shown while still searching; matched sessions cannot be cancelled here. */
    fun cancelSearch() {
        if (matched.get()) return
        if (queueActive.compareAndSet(true, false)) {
            emit(LanMatchmakingEvent.Cancelled)
            close()
        }
    }

    fun close() {
        if (closed) return
        closed = true
        queueActive.set(false)
        guestJob?.cancel()
        canPlay.set(false)
        actions.close()
        stopNsd()
        unregisterNetworkCallback()
        server?.let { runCatching { it.stop(500, 1_500) } }
        server = null
        runCatching { client.close() }
        scope.cancel()
    }

    private suspend fun startHostServer() {
        val instance = embeddedServer(ServerCIO, host = "0.0.0.0", port = LAN_SERVER_PORT) {
            install(WebSockets) {
                pingPeriod = 15.seconds
                timeout = 20.seconds
                maxFrameSize = MAX_FRAME_SIZE
            }
            routing {
                serverWebSocket("/lan") { handleIncomingReservation(this) }
            }
        }
        server = instance
        instance.startSuspend(wait = false)
        trace("cio.listen port=$LAN_SERVER_PORT local=${localIpv4Addresses()}")
    }

    private suspend fun handleIncomingReservation(session: io.ktor.server.websocket.DefaultWebSocketServerSession) {
        trace("ws.accept")
        val first = receiveJson(session) ?: return
        if (first.optString("type") == "battle.result.request") {
            val id = first.optString("matchId")
            val final = LanResultStore(appContext).resultForGuest(id, first.optString("token"))
            session.sendLan(lanFrame("battle.result.response", id, final ?: JSONObject()))
            return
        }
        if (first.optString("type") == "battle.resume") {
            val link = LanBattleHost.Link(session)
            if (activeBattle?.reconnect(first, link) != true) {
                val id = first.optString("matchId")
                val final = LanResultStore(appContext).resultForGuest(id, first.optString("token"))
                if (final != null) session.sendLan(lanFrame("battle.resync", id, final))
            }
            return
        }
        if (first.optString("type") != "reserve") return
        val peer = first.toIdentity() ?: run {
            session.send(jsonMessage("reserve.rejected", "reason" to "INVALID_REQUEST"))
            return
        }
        if (first.optString("friendPair").ifBlank { null } != friendTag ||
            (targetAccountKey != null && peer.accountKey != targetAccountKey)
        ) {
            session.send(jsonMessage("reserve.rejected", "reason" to "FRIEND_MISMATCH"))
            return
        }
        val guestDeck = first.optJSONArray("deck")?.matchDeck() ?: run {
            val reason = if (peer.protocolVersion != identity.protocolVersion) "INCOMPATIBLE_PROTOCOL" else "INVALID_DECK"
            session.send(jsonMessage("reserve.rejected", "reason" to reason))
            return
        }
        val result = synchronized(sessionGate) {
            if (!queueActive.get() || guestAttemptActive.get()) {
                LanReservationResult.Rejected(LanReservationRejection.ALREADY_RESERVED)
            } else reservationBook.reserve(peer)
        }
        val matchId = (result as? LanReservationResult.Accepted)?.matchId
        if (matchId == null) {
            val reason = (result as LanReservationResult.Rejected).reason.name
            trace("reserve.reject role=host reason=$reason")
            if (reason.startsWith("INCOMPATIBLE")) incompatiblePeerSeen.set(true)
            session.send(jsonMessage("reserve.rejected", "reason" to reason))
            return
        }
        try {
            trace("reserve.accept role=host match=$matchId peer=${peer.playerId.take(8)}")
            session.send(jsonMessage("reserve.accepted", "matchId" to matchId, "nickname" to identity.nickname, "accountKey" to identity.accountKey))
            val confirmation = withTimeoutOrNull(RESERVATION_TIMEOUT_MS) { receiveJson(session) }
            if (confirmation?.optString("type") != "reserve.confirm" || confirmation.optString("matchId") != matchId) {
                reservationBook.release(matchId)
                return
            }
            if (!reservationBook.confirm(matchId)) return
            matched.set(true)
            stopNsd()
            emit(LanMatchmakingEvent.Matched(matchId, peer.nickname, 1))
            session.send(jsonMessage("match.committed", "matchId" to matchId))
            val rawLevels = first.optJSONObject("cardLevels")
            val guestLevels = guestDeck.mapNotNull { id ->
                val value = rawLevels?.opt(id) as? Number ?: return@mapNotNull null
                val level = value.toInt()
                if (level in 2..5 && value.toDouble() == level.toDouble()) id to level else null
            }.toMap()
            val host = LanBattleHost(appContext, matchId, actions, canPlay, foreground, deck, guestDeck,
                cardLevels, guestLevels, ::emit)
            val link = LanBattleHost.Link(session)
            activeBattle = host
            val job = scope.launch {
                try {
                    host.run(
                        link,
                        counting = { emit(LanMatchmakingEvent.Countdown(it)) },
                        onStarted = { prepared.set(true); queueActive.set(false) }
                    )
                } catch (cancelled: CancellationException) {
                    if (cancelled !is kotlinx.coroutines.TimeoutCancellationException) throw cancelled
                } catch (error: Exception) {
                    failure("battle.host", error)
                    if (prepared.get()) emit(LanMatchmakingEvent.BattleCancelled)
                } finally {
                    activeBattle = null
                }
            }
            try { link.done.await() } finally { if (!prepared.get()) job.cancel() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure("handshake.host match=$matchId", error)
        } finally {
            if (!prepared.get() && reservationBook.release(matchId) && matched.get()) {
                restartSearchAfterPeerFailure()
            }
        }
    }

    private suspend fun tryConnectToHost(service: NsdServiceInfo, peer: LanPlayerIdentity) {
        if (!queueActive.get() || matched.get() || prepared.get()) return
        if (compareLanPlayerIds(identity.playerId, peer.playerId) <= 0) return
        synchronized(sessionGate) {
            if (reservationBook.isReserved() || !guestAttemptActive.compareAndSet(false, true)) return
        }
        guestJob = scope.launch {
            var committed = false
            var battle: LanBattleGuest? = null
            try {
                val address = if (android.os.Build.VERSION.SDK_INT >= 34) {
                    val addresses = service.hostAddresses
                    (addresses.firstOrNull { it is java.net.Inet4Address } ?: addresses.firstOrNull())?.hostAddress
                } else service.host?.hostAddress
                if (address == null || service.port !in 1..65535) {
                    trace("nsd.invalidEndpoint port=${service.port}")
                    return@launch
                }
                trace("ws.connect role=guest host=${peer.playerId.take(8)} address=$address port=${service.port}")
                client.webSocket(host = address, port = service.port, path = "/lan") {
                    trace("ws.connected role=guest")
                    val socket = this
                    send(jsonMessage(
                        "reserve",
                        "playerId" to identity.playerId,
                        "accountKey" to identity.accountKey,
                        "nickname" to identity.nickname,
                        "protocolVersion" to identity.protocolVersion,
                        "appVersion" to identity.appVersion,
                        "friendPair" to friendTag,
                        "deck" to org.json.JSONArray(deck),
                        "cardLevels" to JSONObject(cardLevels.filterKeys { it in deck })
                    ))
                    val response = withTimeoutOrNull(RESERVATION_TIMEOUT_MS) { receiveJson(socket) } ?: return@webSocket
                    when (response.optString("type")) {
                        "reserve.rejected" -> {
                            trace("reserve.reject role=guest reason=${response.optString("reason")}")
                            if (response.optString("reason").startsWith("INCOMPATIBLE")) incompatiblePeerSeen.set(true)
                            return@webSocket
                        }
                        "reserve.accepted" -> Unit
                        else -> return@webSocket
                    }
                    if (targetAccountKey != null && response.optString("accountKey") != targetAccountKey) return@webSocket
                    val matchId = response.optString("matchId").takeIf(String::isNotBlank) ?: return@webSocket
                    send(jsonMessage("reserve.confirm", "matchId" to matchId))
                    val commit = withTimeoutOrNull(RESERVATION_TIMEOUT_MS) { receiveJson(socket) } ?: return@webSocket
                    if (commit.optString("type") != "match.committed" || commit.optString("matchId") != matchId) return@webSocket
                    committed = true
                    matched.set(true)
                    stopNsd()
                    emit(LanMatchmakingEvent.Matched(matchId, response.optString("nickname").ifBlank { "Jugador local" }, 2))
                    val guest = LanBattleGuest(matchId, actions, canPlay, foreground, LanResultStore(appContext), ::emit)
                    guest.prepare(socket, address, service.port)
                    battle = guest
                    activeGuest = guest
                    try {
                        guest.play(socket, onResumed = {
                            prepared.set(true)
                            queueActive.set(false)
                        })
                    } catch (cancelled: CancellationException) {
                        if (cancelled !is kotlinx.coroutines.TimeoutCancellationException) throw cancelled
                    } catch (error: Exception) {
                        failure("battle.guest", error)
                    }
                }
                if (prepared.get() && !closed) battle?.reconnect(client, address, service.port)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failure("ws.guest", error)
            } finally {
                activeGuest = null
                guestAttemptActive.set(false)
                if (!prepared.get()) trace("ws.guest.finished committed=$committed")
                if (committed && !prepared.get() && queueActive.get()) restartSearchAfterPeerFailure()
            }
        }
    }

    private fun restartSearchAfterPeerFailure() {
        matched.set(false)
        if (queueActive.get()) restartNsd()
    }

    private fun registerNetworkCallback() {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (!networkHasLanTransport(network)) return
                lanNetworks.add(network)
                lanNetworkAvailable = true
                trace("network.available network=$network local=${localIpv4Addresses()}")
                if (queueActive.get() && !matched.get()) startNsd()
            }

            override fun onLost(network: Network) {
                lanNetworks.remove(network)
                lanNetworkAvailable = lanNetworks.isNotEmpty() || hasLanNetwork()
                trace("network.lost network=$network lanAvailable=$lanNetworkAvailable")
                if (!lanNetworkAvailable) {
                    discovered.clear()
                    if (prepared.get()) scope.launch {
                        activeGuest?.background()
                        activeBattle?.networkLost()
                    } else guestJob?.cancel()
                }
                if (!lanNetworkAvailable && matched.get() && !prepared.get()) {
                    guestJob?.cancel()
                    emit(LanMatchmakingEvent.Searching(
                        (android.os.SystemClock.elapsedRealtime() - queueStartedAt) / 1_000L,
                        false,
                        incompatiblePeerSeen.get()
                    ))
                }
            }
        }
        networkCallback = callback
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()
        runCatching {
            connectivity.allNetworks.filter(::networkHasLanTransport).forEach(lanNetworks::add)
            connectivity.registerNetworkCallback(request, callback)
        }.onFailure { failure("network.callback", it) }
    }

    private fun unregisterNetworkCallback() {
        networkCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        networkCallback = null
        lanNetworks.clear()
    }

    private fun hasLanNetwork(): Boolean {
        return connectivity.allNetworks.any(::networkHasLanTransport)
    }

    private fun networkHasLanTransport(network: Network): Boolean {
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    @Synchronized
    private fun startNsd() {
        if (!queueActive.get() || discoveryListener != null || closed) return
        runCatching {
            if (multicastLock?.isHeld != true) {
                multicastLock = wifiManager.createMulticastLock("FortRushLanDiscovery").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "$SERVICE_NAME_PREFIX-${identity.playerId.take(8)}"
                serviceType = SERVICE_TYPE
                port = LAN_SERVER_PORT
                setAttribute("player", identity.playerId)
                setAttribute("protocol", identity.protocolVersion.toString())
                setAttribute("version", identity.appVersion)
                friendTag?.let { setAttribute("pair", it) }

            }
            val registration = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) = trace("nsd.registered name=${info.serviceName} port=$LAN_SERVER_PORT")
                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    trace("nsd.registration.failed code=$errorCode")
                    emit(LanMatchmakingEvent.Failure("No se pudo anunciar FortRush en esta red (código $errorCode)."))
                }
                override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
            }
            registrationListener = registration
            trace("nsd.register port=$LAN_SERVER_PORT")
            nsd.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registration)

            val discovery = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) = trace("nsd.discovery.started type=$serviceType")
                override fun onServiceFound(info: NsdServiceInfo) {
                    if (discoveryListener !== this || !queueActive.get()) return
                    if (info.serviceType.trimEnd('.') != SERVICE_TYPE.trimEnd('.') ||
                        !info.serviceName.startsWith("$SERVICE_NAME_PREFIX-") ||
                        info.serviceName.startsWith("$SERVICE_NAME_PREFIX-${identity.playerId.take(8)}")) return
                    trace("nsd.found name=${info.serviceName}")
                    discovered[info.serviceName] = info
                }
                override fun onServiceLost(info: NsdServiceInfo) {
                    discovered.remove(info.serviceName)
                    trace("nsd.lost name=${info.serviceName}")
                }
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    stopNsd()
                    trace("nsd.discovery.failed code=$errorCode")
                    emit(LanMatchmakingEvent.Failure("No se pudo buscar jugadores en la red local (código $errorCode)."))
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = stopNsd()
            }
            discoveryListener = discovery
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
        }.onFailure { error ->
            stopNsd()
            failure("nsd.start", error)
            emit(LanMatchmakingEvent.Failure(error.message ?: "No se pudo iniciar el descubrimiento LAN."))
        }
    }

    @Synchronized
    private fun restartNsd() {
        stopNsd()
        startNsd()
    }

    @Synchronized
    private fun stopNsd() {
        discoveryListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        discoveryListener = null
        discovered.clear()
        registrationListener?.let { runCatching { nsd.unregisterService(it) } }
        registrationListener = null
        multicastLock?.let { lock ->
            if (lock.isHeld) runCatching { lock.release() }
        }
        multicastLock = null
    }

    private fun resolveNextCandidate() {
        if (guestAttemptActive.get() || reservationBook.isReserved()) return
        val peers = discovered.values.sortedBy { it.serviceName }
        if (peers.isEmpty() || !resolving.compareAndSet(false, true)) return
        val info = peers[Math.floorMod(candidateIndex++, peers.size)]
        val discoveryAtStart = discoveryListener
        try {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    trace("nsd.resolve.failed name=${info.serviceName} code=$errorCode")
                    resolving.set(false)
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    try {
                        if (discoveryListener !== discoveryAtStart || !queueActive.get()) return
                        val id = serviceInfo.attribute("player") ?: run {
                            trace("nsd.resolve.missingPlayer name=${info.serviceName}")
                            return
                        }
                        val order = runCatching { compareLanPlayerIds(identity.playerId, id) }.getOrNull() ?: return
                        if (order == 0) return
                        val protocol = serviceInfo.attribute("protocol")?.toIntOrNull() ?: -1
                        val version = serviceInfo.attribute("version").orEmpty()
                        trace("nsd.resolved peer=${id.take(8)} port=${serviceInfo.port} role=${if (order < 0) "host" else "guest"} protocol=$protocol")
                        if (protocol != identity.protocolVersion || version != identity.appVersion) {
                            incompatiblePeerSeen.set(true)
                            trace("nsd.incompatible peer=${id.take(8)}")
                            return
                        }
                        lanNetworkAvailable = true
                        scope.launch { recoverResults(serviceInfo) }
                        if (order > 0 && serviceInfo.attribute("pair") == friendTag) scope.launch {
                            tryConnectToHost(serviceInfo, LanPlayerIdentity(id, "", "", protocol, version))
                        }
                    } finally {
                        resolving.set(false)
                    }
                }
            })
        } catch (error: Exception) {
            resolving.set(false)
            failure("nsd.resolve", error)
        }
    }

    private suspend fun recoverResults(info: NsdServiceInfo) {
        val address = if (android.os.Build.VERSION.SDK_INT >= 34) {
            info.hostAddresses.firstOrNull { it is java.net.Inet4Address }?.hostAddress
        } else info.host?.hostAddress
        if (address == null || info.port !in 1..65535) return
        val results = LanResultStore(appContext)
        for (ticket in results.guestTickets(address, info.port)) {
            if (!resultQueries.add(ticket.matchId)) continue
            try {
                withTimeoutOrNull(3_000) {
                    client.webSocket(host = address, port = info.port, path = "/lan") {
                        sendLan(lanFrame("battle.result.request", ticket.matchId, JSONObject().put("token", ticket.token)))
                        val reply = expectLan("battle.result.response", ticket.matchId, 2_000)
                        val state = reply.optJSONObject("state")
                        if (state?.optJSONObject("result") != null) {
                            results.save(ticket.matchId, state)
                            results.forgetGuest(ticket.matchId)
                            trace("battle.result.recovered match=${ticket.matchId}")
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failure("battle.result.recovery", error)
            }
        }
    }

    private fun localIpv4Addresses(): List<String> = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { iface -> iface.inetAddresses.toList().filterIsInstance<java.net.Inet4Address>() }
            .mapNotNull { it.hostAddress }
    }.getOrDefault(emptyList())

    private val pendingBattle = java.util.concurrent.atomic.AtomicReference<LanMatchmakingEvent.Battle?>(null)
    private val uiDeliveryPosted = AtomicBoolean(false)

    private fun emit(event: LanMatchmakingEvent) {
        if (event is LanMatchmakingEvent.Battle) {
            pendingBattle.set(event)
            if (uiDeliveryPosted.compareAndSet(false, true)) mainHandler.post {
                uiDeliveryPosted.set(false)
                val recent = pendingBattle.getAndSet(null)
                if (!closed && recent != null) onEvent(recent)
            }
            return
        }
        if (event !is LanMatchmakingEvent.Searching && event !is LanMatchmakingEvent.Battle && event !is LanMatchmakingEvent.Receipt) trace("state=${event.javaClass.simpleName}")
        mainHandler.post {
            if (!closed || event is LanMatchmakingEvent.Failure || event is LanMatchmakingEvent.Cancelled) {
                if (event !is LanMatchmakingEvent.Searching || !matched.get()) onEvent(event)
            }
        }
    }

    private fun JSONObject.toIdentity(): LanPlayerIdentity? {
        val playerId = optString("playerId").takeIf(String::isNotBlank) ?: return null
        val accountKey = optString("accountKey").takeIf { it.matches(Regex("[a-f0-9]{64}")) } ?: return null
        val nickname = optString("nickname").takeIf(String::isNotBlank) ?: return null
        return LanPlayerIdentity(
            playerId,
            accountKey,
            nickname.take(32),
            optInt("protocolVersion", -1),
            optString("appVersion")
        )
    }

    private fun NsdServiceInfo.attribute(key: String): String? =
        runCatching { attributes?.get(key)?.toString(Charsets.UTF_8) }.getOrNull()?.takeIf(String::isNotBlank)

    private suspend fun receiveJson(session: io.ktor.server.websocket.DefaultWebSocketServerSession): JSONObject? =
        withTimeoutOrNull(RESERVATION_TIMEOUT_MS) {
            for (frame in session.incoming) if (frame is Frame.Text) return@withTimeoutOrNull runCatching {
                JSONObject(frame.readText()).also { trace("ws.receive type=${it.optString("type")}") }
            }.getOrNull()
            null
        }

    private suspend fun receiveJson(session: io.ktor.client.plugins.websocket.DefaultClientWebSocketSession): JSONObject? =
        withTimeoutOrNull(RESERVATION_TIMEOUT_MS) {
            for (frame in session.incoming) if (frame is Frame.Text) return@withTimeoutOrNull runCatching {
                JSONObject(frame.readText()).also { trace("ws.receive type=${it.optString("type")}") }
            }.getOrNull()
            null
        }

    private fun jsonMessage(type: String, vararg fields: Pair<String, Any?>): String =
        JSONObject().put("type", type).also { trace("ws.send type=$type") }.also { json -> fields.forEach { (key, value) -> json.put(key, value) } }.toString()

    private companion object {
        const val SERVICE_TYPE = "_fortrush._tcp."
        const val SERVICE_NAME_PREFIX = "FortRush"
        const val LAN_SERVER_PORT = 38_471
        const val MAX_FRAME_SIZE = 262_144L
        const val CONNECTION_TIMEOUT_MS = 12_000L
        const val RESERVATION_TIMEOUT_MS = 12_000L
        const val READY_TIMEOUT_MS = 30_000L
    }
}
