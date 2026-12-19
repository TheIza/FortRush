package org.TheIza.fortrush.ui

import android.os.SystemClock

import android.util.Log
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import org.json.JSONObject
import org.TheIza.fortrush.data.nickname.CardProgress
import org.TheIza.fortrush.data.nickname.NicknameApiException
import org.TheIza.fortrush.data.nickname.NicknameProfile
import org.TheIza.fortrush.data.nickname.OfflineChestStore
import org.TheIza.fortrush.data.nickname.progressionErrorMessage
import org.TheIza.fortrush.data.nickname.profileProgression
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.TheIza.fortrush.data.nickname.NicknameRepository
import org.TheIza.fortrush.data.nickname.Friend
import org.TheIza.fortrush.data.matchmaking.lanAccountKey
import org.TheIza.fortrush.ui.Screen.FriendsScreen
import org.TheIza.fortrush.data.nickname.ProfileProgression
import org.TheIza.fortrush.data.nickname.cardProgress
import org.TheIza.fortrush.data.nickname.defaultUpgradeCosts
import org.TheIza.fortrush.data.matchmaking.LanMatchmakingEvent
import org.TheIza.fortrush.data.matchmaking.LanMatchmakingRepository
import org.TheIza.fortrush.data.matchmaking.MatchmakingConnection
import org.TheIza.fortrush.data.matchmaking.MatchmakingEvent
import org.TheIza.fortrush.data.matchmaking.MatchmakingRepository
import org.TheIza.fortrush.data.matchmaking.MatchMap
import org.TheIza.fortrush.data.matchmaking.MatchEconomySnapshot
import org.TheIza.fortrush.data.matchmaking.MatchGameResult
import org.TheIza.fortrush.data.matchmaking.MatchGameSnapshot
import org.TheIza.fortrush.data.matchmaking.MatchTroopCard
import org.TheIza.fortrush.data.matchmaking.MatchTowerCard
import org.TheIza.fortrush.data.matchmaking.LanTrainingSession
import org.TheIza.fortrush.ui.Screen.CardsScreen
import org.TheIza.fortrush.ui.Screen.ChestScreen
import org.TheIza.fortrush.ui.Screen.DailyGiftDialog
import org.TheIza.fortrush.ui.Screen.HomeScreen
import org.TheIza.fortrush.ui.Screen.ProfileScreen
import org.TheIza.fortrush.ui.Screen.MatchmakingScreen
import org.TheIza.fortrush.ui.Screen.MatchmakingStage
import org.TheIza.fortrush.ui.Screen.BattleArenaScreen
import org.TheIza.fortrush.data.matchmaking.defaultMatchDeck
import org.TheIza.fortrush.data.matchmaking.LocalDeckStore
import org.TheIza.fortrush.ui.Screen.ArenaTowerKind
import org.TheIza.fortrush.ui.Screen.ArenaTowerPlacement
import org.TheIza.fortrush.ui.components.FortRushBottomBar
import org.TheIza.fortrush.ui.components.FortRushScreenBackground
import org.TheIza.fortrush.ui.components.GameImages
import org.TheIza.fortrush.ui.components.NicknameConnectionErrorDialog
import org.TheIza.fortrush.ui.components.NicknameDialog
import org.TheIza.fortrush.ui.theme.FortRushTheme
import org.TheIza.fortrush.R

enum class MainDestination { CARDS, HOME, CHEST, PROFILE, MATCHMAKING, FRIENDS }

private enum class BattleMode(val label: String) {
    LOCAL("Local"), ONLINE("Online"), TRAINING("Modo solitario")
}

private fun buildTowerRejectionMessage(reason: String): String = when (reason) {
    "UNKNOWN_SLOT" -> "Ese hueco no pertenece a este mapa."
    "NOT_YOUR_SLOT" -> "Solo puedes construir en tus propios huecos."
    "NOT_YOUR_TOWER" -> "No puedes vender esa torre."
    "SLOT_OCCUPIED" -> "Ese hueco ya tiene una torre."
    "CARD_NOT_IN_DECK" -> "Esa carta no pertenece al mazo de esta partida."
    "NOT_A_TOWER_CARD" -> "Esa carta no permite construir una torre."
    "NOT_ENOUGH_COINS" -> "No tienes monedas suficientes para jugar esa carta."
    "ON_COOLDOWN" -> "Espera a que la carta vuelva a estar disponible."
    "INVALID_STATE" -> "La partida no está en una fase que permita esa acción."
    "INVALID_POSITION" -> "Suelta la tropa sobre el camino en tu zona de despliegue."
    "NOT_A_TROOP_CARD" -> "Esa carta no permite desplegar tropas."
    "TROOP_LIMIT_REACHED" -> "Ya tienes el máximo de tropas en el camino."
    else -> "El servidor rechazó la acción ($reason)."
}

@Composable
fun FortRushApp(
    userId: String,
    onSignOut: () -> Unit = {},
    localNetworkPermissionGranted: Boolean = true,
    localNetworkPermissionResult: Boolean? = null,
    onRequestLocalNetworkPermission: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        listOf(R.drawable.fr_fondo_inicio, R.drawable.fr_fondo_cartas, R.drawable.fr_fondo_usuario)
            .forEach { GameImages.load(context.applicationContext, it) }
    }
    val deckStore = remember(context) { LocalDeckStore(context) }
    var selectedDeck by remember(userId, deckStore) { mutableStateOf(deckStore.load(userId)) }
    var activeDeck by remember(userId) { mutableStateOf(defaultMatchDeck) }
    var onlineEnabled by remember(userId) { mutableStateOf(true) }
    var battleMode by remember(userId) { mutableStateOf(BattleMode.ONLINE) }
    val repository = remember { NicknameRepository() }
    val matchmakingRepository = remember { MatchmakingRepository() }
    var profile by remember(userId) { mutableStateOf<NicknameProfile?>(null) }
    var isLoading by remember(userId) { mutableStateOf(true) }
    var loadError by remember(userId) { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val soloStore = remember(context, userId) { org.TheIza.fortrush.data.nickname.SoloRewardsStore(context, userId) }
    var activeSoloId by remember(userId) { mutableStateOf<String?>(null) }
    var soloRewardRevision by remember(userId) { mutableIntStateOf(0) }
    val chestStore = remember(context, userId) { OfflineChestStore(context, userId) }
    val progressionMutex = remember(userId) { Mutex() }
    var userCoins by remember(userId) { mutableIntStateOf(chestStore.current()?.coins ?: 0) }
    var progression by remember(userId) { mutableStateOf(chestStore.current()) }
    var cachedCards by remember(userId) { mutableStateOf(chestStore.current()?.cards.orEmpty()) }
    val progressionPreferences = remember(context) { context.getSharedPreferences("fort_rush_progression", 0) }
    val cardProgress = cachedCards
    val cardLevels = cardProgress.mapValues { (_, card) -> card.level }.filterValues { it > 1 }
    var progressionAction by remember(userId) { mutableStateOf<String?>(null) }
    var progressionError by remember(userId) { mutableStateOf<String?>(null) }
    var chestLoot by remember(userId) { mutableStateOf<List<String>>(emptyList()) }
    var chestOpeningId by remember(userId) { mutableLongStateOf(0L) }
    var showDailyGift by remember(userId) { mutableStateOf(false) }
    var foregroundVisits by remember { mutableIntStateOf(0) }
    var matchFriend by remember(userId) { mutableStateOf<Friend?>(null) }
    var destination by rememberSaveable(userId) { mutableStateOf(MainDestination.HOME) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var showCooldownDialog by remember { mutableStateOf(false) }
    var matchmakingConnection by remember { mutableStateOf<MatchmakingConnection?>(null) }
    var onlineAttempt by remember { mutableIntStateOf(0) }
    var onlineMatchId by remember(userId) { mutableStateOf<String?>(null) }
    var retryOnlineAt by remember { mutableStateOf<Long?>(null) }
    var matchmakingStage by remember { mutableStateOf(MatchmakingStage.SEARCHING) }
    var queuePosition by remember { mutableIntStateOf(0) }
    var opponentNickname by remember { mutableStateOf<String?>(null) }
    var opponentNumber by remember { mutableIntStateOf(1) }
    var sharedMap by remember { mutableStateOf<MatchMap?>(null) }
    var matchEconomy by remember { mutableStateOf<MatchEconomySnapshot?>(null) }
    var gameState by remember { mutableStateOf<MatchGameSnapshot?>(null) }
    var matchResult by remember { mutableStateOf<MatchGameResult?>(null) }
    var towerPlacements by remember { mutableStateOf<List<ArenaTowerPlacement>>(emptyList()) }
    var pendingTowerActions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var pendingTroopActions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var towerBuildError by remember { mutableStateOf<String?>(null) }
    var trainingSession by remember(userId) { mutableStateOf<LanTrainingSession?>(null) }
    var lanPaused by remember { mutableStateOf(false) }
    var opponentReconnectDeadline by remember { mutableStateOf<Long?>(null) }
    var reconnectDeadline by remember { mutableStateOf<Long?>(null) }
    var snapshotReceivedAt by remember { mutableStateOf<Long?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var matchmakingError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val currentProfile by rememberUpdatedState(profile)

    var showLongSearchNotice by remember { mutableStateOf(false) }
    var localNetworkAvailable by remember { mutableStateOf(false) }
    var incompatibleLocalPeerSeen by remember { mutableStateOf(false) }
    var waitingForLocalPermission by remember { mutableStateOf(false) }
    var lanMatchmakingRepository by remember(userId) { mutableStateOf<LanMatchmakingRepository?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(userId, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    lanMatchmakingRepository?.foregroundChanged(true)
                    foregroundVisits++
                }
                Lifecycle.Event.ON_STOP -> lanMatchmakingRepository?.foregroundChanged(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            lanMatchmakingRepository?.close()
            trainingSession?.close()
            onlineAttempt++
            matchmakingConnection?.close()
        }
    }
    fun handleBattleEvent(event: LanMatchmakingEvent) {
        when (event) {
            is LanMatchmakingEvent.Searching -> {
                matchmakingStage = MatchmakingStage.SEARCHING
                queuePosition = 0
                showLongSearchNotice = event.elapsedSeconds >= 30
                localNetworkAvailable = event.networkAvailable
                incompatibleLocalPeerSeen = event.incompatiblePeerSeen
            }
            is LanMatchmakingEvent.Matched -> {
                opponentNickname = event.opponentNickname
                opponentNumber = event.playerNumber
                matchmakingStage = MatchmakingStage.CONFIRMING
            }
            is LanMatchmakingEvent.Countdown -> {
                countdown = event.seconds
                matchmakingStage = MatchmakingStage.COUNTDOWN
            }
            is LanMatchmakingEvent.Battle -> {
                sharedMap = event.map
                if (matchEconomy != event.economy) matchEconomy = event.economy
                if (gameState?.towers != event.snapshot.towers) towerPlacements = arenaTowers(event.snapshot, event.map)
                gameState = event.snapshot
                snapshotReceivedAt = event.receivedAtMs
                if (!event.paused) reconnectDeadline = null
                matchResult = event.snapshot.result
                lanPaused = event.paused && event.snapshot.result == null
                matchmakingStage = MatchmakingStage.STARTED
            }
            is LanMatchmakingEvent.SoloFinished -> {
                activeSoloId = event.proof.getString("matchId")
                soloRewardRevision++
            }
            is LanMatchmakingEvent.Receipt -> {
                pendingTowerActions = pendingTowerActions - event.actionId
                pendingTroopActions = pendingTroopActions - event.actionId
                towerBuildError = event.reason?.let(::buildTowerRejectionMessage)
            }
            is LanMatchmakingEvent.OpponentConnection -> opponentReconnectDeadline = event.deadlineMs
            is LanMatchmakingEvent.Reconnecting -> {
                reconnectDeadline = event.deadlineMs
                lanPaused = true
                pendingTowerActions = emptyMap()
                pendingTroopActions = emptyMap()
            }
            LanMatchmakingEvent.Paused -> {
                lanPaused = true
                pendingTowerActions = emptyMap()
                pendingTroopActions = emptyMap()
            }
            LanMatchmakingEvent.BattleCancelled -> {
                lanMatchmakingRepository?.close()
                lanMatchmakingRepository = null
                lanPaused = false
                sharedMap = null
                matchmakingError = "Se perdió la conexión local. La partida se ha cancelado."
                matchmakingStage = MatchmakingStage.ERROR
            }
            is LanMatchmakingEvent.Failure -> {
                lanMatchmakingRepository?.close()
                lanMatchmakingRepository = null
                matchmakingError = event.message
                matchmakingStage = MatchmakingStage.ERROR
            }
            LanMatchmakingEvent.Cancelled -> {
                lanMatchmakingRepository?.close()
                lanMatchmakingRepository = null
                destination = MainDestination.HOME
            }
        }
    }

    fun startLanSession() {
        val nickname = profile?.nickname ?: run {
            matchmakingStage = MatchmakingStage.ERROR
            matchmakingError = "No se pudo cargar tu apodo. Vuelve a Inicio e inténtalo otra vez."
            return
        }
        lanMatchmakingRepository?.close()
        lateinit var lan: LanMatchmakingRepository
        activeDeck = selectedDeck.toList()
        lan = LanMatchmakingRepository(context, userId, nickname, activeDeck, cardLevels, matchFriend?.id?.let(::lanAccountKey)) { event ->
            scope.launch {
                if (lanMatchmakingRepository !== lan) return@launch
                handleBattleEvent(event)
            }
        }
        lanMatchmakingRepository = lan
        lan.start()
    }

    fun startLanMatchmaking(friend: Friend? = null) {
        matchFriend = friend
        battleMode = BattleMode.LOCAL
        Log.i("FortRushLAN", "Jugar transport=LAN build=lan-estabilidad-1 permission=$localNetworkPermissionGranted")
        trainingSession?.close()
        trainingSession = null
        lanPaused = false
        reconnectDeadline = null
        opponentReconnectDeadline = null
        snapshotReceivedAt = null
        matchmakingStage = MatchmakingStage.SEARCHING
        matchmakingError = null
        queuePosition = 0
        opponentNickname = null
        sharedMap = null
        matchEconomy = null
        towerPlacements = emptyList()
        pendingTowerActions = emptyMap()
        towerBuildError = null
        countdown = 0
        showLongSearchNotice = false
        localNetworkAvailable = false
        incompatibleLocalPeerSeen = false
        destination = MainDestination.MATCHMAKING
        if (localNetworkPermissionGranted) startLanSession()
        else waitingForLocalPermission = true.also { onRequestLocalNetworkPermission() }
    }

    LaunchedEffect(localNetworkPermissionResult, waitingForLocalPermission) {
        if (waitingForLocalPermission && localNetworkPermissionResult != null) {
            waitingForLocalPermission = false
            if (localNetworkPermissionResult) startLanSession()
            else {
                matchmakingStage = MatchmakingStage.ERROR
                matchmakingError = "FortRush necesita permiso para buscar al otro jugador en la red local. Actívalo en Ajustes de Android y vuelve a intentarlo."
            }
        }
    }

    fun cancelMatchmaking() {
        waitingForLocalPermission = false
        lanMatchmakingRepository?.close()
        lanMatchmakingRepository = null
        onlineAttempt++
        onlineMatchId = null
        retryOnlineAt = null
        matchmakingConnection?.close()
        matchmakingConnection = null
        destination = if (matchFriend == null) MainDestination.HOME else MainDestination.FRIENDS
        matchFriend = null
    }

    fun resetOnlineSearch() {
        battleMode = BattleMode.ONLINE
        matchmakingConnection?.close()
        matchmakingConnection = null
        onlineMatchId = null
        retryOnlineAt = null
        activeDeck = selectedDeck.toList()
        trainingSession?.close()
        trainingSession = null
        lanPaused = false
        reconnectDeadline = null
        opponentReconnectDeadline = null
        snapshotReceivedAt = null
        matchmakingStage = MatchmakingStage.SEARCHING
        matchmakingError = null
        queuePosition = 0
        opponentNickname = null
        sharedMap = null
        matchEconomy = null
        gameState = null
        matchResult = null
        towerPlacements = emptyList()
        pendingTowerActions = emptyMap()
        pendingTroopActions = emptyMap()
        towerBuildError = null
        countdown = 0
        destination = MainDestination.MATCHMAKING
    }

    fun applyOnlineSnapshot(event: MatchmakingEvent.Started) {
        onlineMatchId = event.matchId
        retryOnlineAt = null
        reconnectDeadline = null
        opponentReconnectDeadline = null
        lanPaused = false
        snapshotReceivedAt = SystemClock.elapsedRealtime()
        sharedMap = event.map
        matchEconomy = event.economy
        gameState = event.state
        matchResult = event.state.result
        towerPlacements = arenaTowers(event.state, event.map)
        pendingTowerActions = emptyMap()
        pendingTroopActions = emptyMap()
        towerBuildError = null
        matchmakingStage = MatchmakingStage.STARTED
    }

    fun retryOnlineConnection() {
        matchmakingConnection?.close()
        matchmakingConnection = null
        if (reconnectDeadline == null) {
            reconnectDeadline = SystemClock.elapsedRealtime() + 30_000L
        }
        lanPaused = true
        pendingTowerActions = emptyMap()
        pendingTroopActions = emptyMap()
        retryOnlineAt = SystemClock.elapsedRealtime() + 1_000L
    }

    fun openOnlineConnection(resumeMatchId: String? = null) {
        val attempt = ++onlineAttempt
        matchmakingRepository.connect(
            deck = activeDeck,
            resumeMatchId = resumeMatchId,
            targetUid = matchFriend?.id,
            onConnected = {
                scope.launch {
                    if (onlineAttempt == attempt) matchmakingConnection = it
                    else it.close()
                }
            },
            onEvent = { event ->
                scope.launch {
                    if (onlineAttempt != attempt) return@launch
                    when (event) {
                        is MatchmakingEvent.Waiting -> { matchmakingStage = MatchmakingStage.SEARCHING; queuePosition = event.position }
                        is MatchmakingEvent.Found -> {
                            opponentNickname = event.opponentNickname
                            opponentNumber = event.playerNumber
                            sharedMap = event.map
                            matchmakingStage = MatchmakingStage.LOADING_MAP
                        }
                        is MatchmakingEvent.Countdown -> { countdown = event.seconds; matchmakingStage = MatchmakingStage.COUNTDOWN }
                        is MatchmakingEvent.Started -> {
                            applyOnlineSnapshot(event)
                        }
                        is MatchmakingEvent.Resumed -> {
                            opponentNumber = event.playerNumber
                            opponentNickname = event.opponentNickname
                            applyOnlineSnapshot(event.match)
                        }
                        is MatchmakingEvent.ResumeRejected -> {
                            if (event.code == "RESULT_PENDING") retryOnlineConnection()
                            else {
                                onlineMatchId = null
                                retryOnlineAt = null
                                reconnectDeadline = null
                                opponentReconnectDeadline = null
                                lanPaused = false
                                matchmakingStage = MatchmakingStage.ERROR
                                matchmakingError = if (event.code == "CONNECTION_REPLACED") {
                                    "Esta partida se abrió en otro dispositivo."
                                } else "El servidor ya no tiene disponible esta partida."
                            }
                        }
                        is MatchmakingEvent.GameState -> {
                            if (gameState == null || event.state.sequence > gameState!!.sequence) {
                                snapshotReceivedAt = SystemClock.elapsedRealtime()
                                gameState = event.state
                                sharedMap?.let { towerPlacements = arenaTowers(event.state, it) }
                                matchEconomy = event.economy
                                if (event.state.result != null) matchResult = event.state.result
                            }
                        }
                        is MatchmakingEvent.TroopsDeployed -> {
                            pendingTroopActions = pendingTroopActions - event.actionId
                            matchEconomy = event.economy
                            towerBuildError = null
                        }
                        is MatchmakingEvent.MatchResult -> { matchResult = event.result }
                        is MatchmakingEvent.TowerBuilt -> {
                            val owner = event.ownerPlayerNumber
                            val slotIndex = sharedMap?.slotMetadata
                                ?.firstOrNull { it.id == event.slotId }
                                ?.slotIndex
                            val kind = ArenaTowerKind.entries.firstOrNull { it.card.wireId == event.card }
                            pendingTowerActions = pendingTowerActions - event.actionId
                            if (slotIndex == null || kind == null) {
                                towerBuildError = "El servidor confirmó una torre en un hueco que no está en este mapa."
                            } else {
                                towerPlacements = towerPlacements
                                    .filterNot { it.ownerPlayerNumber == owner && it.slotId == event.slotId } +
                                    ArenaTowerPlacement(owner, slotIndex, kind, event.slotId)
                                // The server snapshot is always for this connected recipient,
                                // regardless of which player placed the tower.
                                matchEconomy = event.economy
                                towerBuildError = null
                            }
                        }
                        is MatchmakingEvent.ActionRejected -> {
                            pendingTowerActions = pendingTowerActions - event.actionId
                            pendingTroopActions = pendingTroopActions - event.actionId
                            towerBuildError = buildTowerRejectionMessage(event.reason)
                        }
                        is MatchmakingEvent.TowerSold -> {
                            pendingTowerActions = pendingTowerActions - event.actionId
                            towerPlacements = towerPlacements.filterNot { it.slotId == event.slotId }
                            matchEconomy = event.economy
                            towerBuildError = "Torre vendida: +${event.refund} monedas."
                        }
                        MatchmakingEvent.QueueCancelled -> {
                            matchmakingConnection?.close()
                            matchmakingConnection = null
                            destination = MainDestination.HOME
                        }
                        is MatchmakingEvent.Cancelled -> {
                            if (event.requeued) {
                                matchmakingStage = MatchmakingStage.SEARCHING
                                queuePosition = 1
                                opponentNickname = null
                                sharedMap = null
                            } else {
                                matchmakingConnection?.close()
                                matchmakingConnection = null
                                destination = MainDestination.HOME
                            }
                        }
                        is MatchmakingEvent.Failure -> {
                            if (matchResult != null) return@launch
                            if (onlineMatchId != null) {
                                retryOnlineConnection()
                                return@launch
                            }
                            matchmakingConnection?.close()
                            matchmakingConnection = null
                            matchmakingStage = MatchmakingStage.ERROR
                            matchmakingError = event.message
                        }
                    }
                }
            }
        )
    }

    fun startOnlineMatchmaking(friend: Friend? = null) {
        matchFriend = friend
        resetOnlineSearch()
        openOnlineConnection()
    }
    LaunchedEffect(retryOnlineAt) {
        val retryAt = retryOnlineAt ?: return@LaunchedEffect
        delay((retryAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        val matchId = onlineMatchId ?: return@LaunchedEffect
        retryOnlineAt = null
        openOnlineConnection(matchId)
    }
    LaunchedEffect(reconnectDeadline, battleMode) {
        val deadline = reconnectDeadline ?: return@LaunchedEffect
        if (battleMode != BattleMode.ONLINE) return@LaunchedEffect
        // The server owns the 30-second window. Keep trying briefly to fetch the
        // final result when its outcome also depends on the other player's deadline.
        delay((deadline + 35_000L - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        onlineAttempt++
        matchmakingConnection?.close()
        matchmakingConnection = null
        retryOnlineAt = null
        reconnectDeadline = null
        opponentReconnectDeadline = null
        lanPaused = false
        matchmakingStage = MatchmakingStage.ERROR
        matchmakingError = "No se pudo recuperar el resultado. Comprueba Internet e inténtalo de nuevo."
    }

    fun retryOnlineFromError() {
        if (onlineMatchId != null) {
            matchmakingStage = MatchmakingStage.STARTED
            retryOnlineConnection()
        } else {
            startOnlineMatchmaking(matchFriend)
        }
    }

    BackHandler(enabled = destination == MainDestination.FRIENDS) {
        destination = MainDestination.HOME
    }

    BackHandler(enabled = battleMode != BattleMode.TRAINING && destination == MainDestination.MATCHMAKING) {
        if (matchmakingStage in setOf(MatchmakingStage.SEARCHING, MatchmakingStage.ERROR, MatchmakingStage.PREPARED)) cancelMatchmaking()
    }
    fun startTraining() {
        matchFriend = null
        battleMode = BattleMode.TRAINING
        lanMatchmakingRepository?.close()
        lanMatchmakingRepository = null
        trainingSession?.close()
        matchmakingConnection?.close()
        matchmakingConnection = null
        matchmakingStage = MatchmakingStage.CONFIRMING
        queuePosition = 0
        opponentNickname = "Enemigo bot"
        opponentNumber = 1
        sharedMap = null
        matchEconomy = null
        gameState = null
        matchResult = null
        lanPaused = false
        reconnectDeadline = null
        opponentReconnectDeadline = null
        snapshotReceivedAt = null
        towerPlacements = emptyList()
        pendingTowerActions = emptyMap()
        pendingTroopActions = emptyMap()
        towerBuildError = null
        countdown = 0
        matchmakingError = null
        destination = MainDestination.MATCHMAKING
        lateinit var session: LanTrainingSession
        activeDeck = selectedDeck.toList()
        session = LanTrainingSession(context, scope, activeDeck, cardLevels, soloStore) { event ->
            scope.launch {
                if (trainingSession === session) handleBattleEvent(event)
            }
        }
        trainingSession = session
        session.start()
    }
    LaunchedEffect(matchmakingStage, sharedMap) {
        if (matchmakingStage == MatchmakingStage.LOADING_MAP && sharedMap != null) {
            // Geometry has decoded successfully; no map preview is needed before countdown.
            matchmakingConnection?.mapLoaded()
        }
    }

    fun requestTowerBuild(card: MatchTowerCard, slotId: String): Boolean {
        if (matchmakingStage != MatchmakingStage.STARTED || lanPaused) return false
        val lan = lanMatchmakingRepository
        val training = trainingSession
        val actionId = (if (training != null) training.action("build", card = card.wireId, slotId = slotId)
            else if (lan != null) lan.battleAction("build", card = card.wireId, slotId = slotId)
            else matchmakingConnection?.buildTower(card, slotId)) ?: return false
        pendingTowerActions = pendingTowerActions + (actionId to slotId)
        towerBuildError = null
        return true
    }

    fun requestTroopDeploy(card: MatchTroopCard, position: Float): Boolean {
        if (matchmakingStage != MatchmakingStage.STARTED || lanPaused) return false
        val lan = lanMatchmakingRepository
        val training = trainingSession
        val actionId = (if (training != null) training.action("deploy", card = card.wireId, position = position)
            else if (lan != null) lan.battleAction("deploy", card = card.wireId, position = position)
            else matchmakingConnection?.deployTroop(card, position)) ?: return false
        pendingTroopActions = pendingTroopActions + (actionId to card.wireId)
        towerBuildError = null
        return true
    }

    fun requestTowerSale(slotId: String): Boolean {
        if (matchmakingStage != MatchmakingStage.STARTED || lanPaused || gameState?.phase != "IN_MATCH") return false
        val lan = lanMatchmakingRepository
        val training = trainingSession
        val actionId = (if (training != null) training.action("sell", slotId = slotId)
            else if (lan != null) lan.battleAction("sell", slotId = slotId)
            else matchmakingConnection?.sellTower(slotId)) ?: return false
        pendingTowerActions = pendingTowerActions + (actionId to slotId)
        towerBuildError = null
        return true
    }

    fun surrender() {
        if (matchmakingStage != MatchmakingStage.STARTED || lanPaused) return
        val lan = lanMatchmakingRepository
        val training = trainingSession
        if (training != null) training.action("surrender")
        else if (lan != null) lan.battleAction("surrender") else matchmakingConnection?.surrender()
    }

    fun returnHomeAfterMatch() {
        onlineAttempt++
        onlineMatchId = null
        retryOnlineAt = null
        reconnectDeadline = null
        opponentReconnectDeadline = null
        trainingSession?.close()
        trainingSession = null
        lanMatchmakingRepository?.close()
        lanMatchmakingRepository = null
        lanPaused = false
        matchmakingConnection?.close()
        matchmakingConnection = null
        matchmakingStage = MatchmakingStage.SEARCHING
        sharedMap = null
        gameState = null
        matchResult = null
        matchEconomy = null
        towerPlacements = emptyList()
        pendingTowerActions = emptyMap()
        pendingTroopActions = emptyMap()
        destination = MainDestination.HOME
    }

    BackHandler(enabled = battleMode == BattleMode.TRAINING && destination == MainDestination.MATCHMAKING) {
        returnHomeAfterMatch()
    }

    fun showProgression(value: ProfileProgression) {
        progression = value
        cachedCards = value.cards
        userCoins = value.coins
    }

    fun applyProgression(value: ProfileProgression?) {
        if (value != null) showProgression(chestStore.receive(value))
    }

    fun connected(): Boolean {
        val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        return manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    suspend fun synchronizeChests() {
        for (requestId in chestStore.pending()) {
            try {
                val receipt = repository.progress("chest", requestId)
                showProgression(chestStore.acknowledge(requestId, receipt.progression))
            } catch (error: NicknameApiException) {
                if (error.code != "CHEST_NOT_ENOUGH_COINS") throw error
                val confirmed = requireNotNull(repository.loadProfile().progression)
                showProgression(chestStore.acknowledge(requestId, confirmed))
                progressionError = "Tu saldo cambió en otro dispositivo. Se ha deshecho el cofre que no pudo confirmarse."
            }
        }
    }

    var networkOnline by remember(userId) { mutableStateOf(false) }
    DisposableEffect(context, userId) {
        val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, capabilities: android.net.NetworkCapabilities) {
                val online = capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                scope.launch { networkOnline = online }
            }

            override fun onLost(network: android.net.Network) {
                scope.launch { networkOnline = false }
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }

    LaunchedEffect(userId, foregroundVisits, chestOpeningId, soloRewardRevision, profile?.nickname, networkOnline) {
        if (profile?.nickname == null || !connected()) return@LaunchedEffect
        progressionMutex.withLock {
            try {
                for (proof in kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { soloStore.pending() }) {
                    try {
                    val receipt = repository.settleSolo(proof)
                    applyProgression(receipt.getJSONObject("progression").profileProgression())
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { soloStore.acknowledge(proof.getString("matchId")) }
                    if (activeSoloId == proof.getString("matchId")) {
                        matchResult = matchResult?.copy(profileRewardCoins = receipt.getInt("coinsAwarded"), profileRewardSettled = true)
                    }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        android.util.Log.w("FortRushSolo", "Se conserva una recompensa pendiente: ${error.javaClass.simpleName}")
                    }
                }
                synchronizeChests()
                if (progression == null) applyProgression(repository.loadProfile().progression)
                chestStore.tickets(repository.loadOfflineChests())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Pending purchases remain on disk and retry on the next visit.
            }
        }
    }

    fun runProgression(action: String, card: String? = null, expectedCopies: Int? = null) {
        if (progressionAction != null) return
        progressionAction = action
        progressionError = null
        if (action == "chest") {
            try {
                val receipt = chestStore.open()
                showProgression(receipt.progression)
                chestLoot = receipt.loot
                chestOpeningId++
                scope.launch {
                    progressionMutex.withLock {
                        try {
                            if (connected()) {
                                synchronizeChests()
                                chestStore.tickets(repository.loadOfflineChests())
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // The persisted purchase will be sent again with its original ID.
                        }
                    }
                }
            } catch (error: Exception) {
                progressionError = error.message ?: "No se pudo abrir el cofre."
            } finally {
                progressionAction = null
            }
            return
        }
        scope.launch {
          progressionMutex.withLock {
            val key = "$userId/$action/${card.orEmpty()}"
            try {
                if (chestStore.pending().isNotEmpty()) synchronizeChests()
                if (action == "refresh") {
                    applyProgression(requireNotNull(repository.loadProfile().progression) {
                        "El servidor no pudo cargar los regalos ni los cofres."
                    })
                } else {
                    val requestId = progressionPreferences.getString(key, null) ?: UUID.randomUUID().toString().also {
                        progressionPreferences.edit().putString(key, it).commit()
                    }
                    val receipt = repository.progress(action, requestId, card, expectedCopies)
                    progressionPreferences.edit().remove(key).apply()
                    applyProgression(receipt.progression)
                    if (action == "chest") chestLoot = receipt.loot
                    if (action == "daily") showDailyGift = false
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                progressionError = progressionErrorMessage(error)
                if (error is NicknameApiException && error.code in setOf(
                        "DAILY_ALREADY_CLAIMED", "UPGRADE_COST_CHANGED", "CARD_NOT_ENOUGH_COPIES", "CARD_MAX_LEVEL"
                    )) {
                    try {
                        applyProgression(repository.loadProfile().progression)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Keep the server message and allow retrying the refresh.
                    }
                }
            } finally {
                progressionAction = null
            }
          }
        }
    }

    LaunchedEffect(destination, foregroundVisits) {
        if (destination != MainDestination.HOME) return@LaunchedEffect
        val lastDate = progression?.daily?.date ?: return@LaunchedEffect
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        if (lastDate != today) runProgression("refresh")
    }

    LaunchedEffect(destination, progression?.daily, profile?.nickname, showNicknameDialog) {
        val daily = progression?.daily ?: return@LaunchedEffect
        if (destination != MainDestination.HOME || profile?.nickname.isNullOrBlank() ||
            showNicknameDialog || !daily.available) return@LaunchedEffect
        val key = "$userId/dailyShown"
        if (progressionPreferences.getString(key, null) != daily.date) {
            progressionPreferences.edit().putString(key, daily.date).apply()
            showDailyGift = true
        }
    }

    LaunchedEffect(userId, refreshKey) {
        isLoading = true
        loadError = null
        try {
            val loadedProfile = repository.loadProfile()
            applyProgression(loadedProfile.progression)
            val nicknameFromFirestore = currentProfile?.nickname
            // A late API response with an empty profile must not overwrite a nickname
            // already observed in the authenticated user's Firestore document.
            profile = if (loadedProfile.nickname.isNullOrBlank() && !nicknameFromFirestore.isNullOrBlank()) {
                currentProfile
            } else {
                loadedProfile
            }
        } catch (error: Exception) {
            if (currentProfile?.nickname.isNullOrBlank()) loadError = error.message ?: "No se pudo cargar tu perfil."
        } finally {
            isLoading = false
        }
    }

    DisposableEffect(userId) {
        val registration = FirebaseFirestore.getInstance().collection("Usuarios").document(userId)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null && snapshot.exists()) {
                    if (chestStore.pending().isEmpty() && (!snapshot.metadata.isFromCache || progression == null)) {
                        userCoins = snapshot.getLong("monedas")?.toInt() ?: 0
                        cachedCards = snapshot.getString("progresoCartas")?.let {
                            runCatching { JSONObject(it).cardProgress() }.getOrNull()
                        }.orEmpty()
                        progression?.let { current ->
                            applyProgression(current.copy(coins = userCoins, cards = cachedCards))
                        }
                    }
                    val nickname = snapshot.getString("apodo")?.takeIf(String::isNotBlank)
                    val current = currentProfile
                    if (nickname != null) {
                        loadError = null
                        isLoading = false
                    }
                    if (nickname != null && current?.nickname != nickname) {
                        profile = current?.copy(
                            nickname = nickname,
                            normalized = snapshot.getString("apodoNormalizado") ?: nickname.lowercase(Locale.ROOT)
                        ) ?: NicknameProfile(
                            nickname = nickname,
                            normalized = snapshot.getString("apodoNormalizado") ?: nickname.lowercase(Locale.ROOT),
                            lastChangedAt = null,
                            changeRemainingMs = 0L,
                            changeAvailableAt = null
                        )
                        if (current?.nickname.isNullOrBlank()) showNicknameDialog = false
                    }
                }
            }
        onDispose { registration.remove() }
    }

    LaunchedEffect(profile, loadError, isLoading) {
        if (!isLoading && loadError == null && profile?.nickname.isNullOrBlank()) showNicknameDialog = true
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF17232D))) {
        when {
            isLoading -> {
                FortRushScreenBackground(R.drawable.fr_fondo_inicio)
                Text("Cargando tu perfil…", Modifier.align(Alignment.Center), color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
            loadError != null -> {
                FortRushScreenBackground(R.drawable.fr_fondo_inicio)
                NicknameConnectionErrorDialog(message = loadError!!, onRetry = { refreshKey++ }, onSignOut = onSignOut)
            }
            profile?.nickname.isNullOrBlank() -> {
                FortRushScreenBackground(R.drawable.fr_fondo_inicio)
                NicknameDialog(
                    title = "¡Hola, guerrero! ¿Cuál es tu apodo?",
                    repository = repository,
                    dismissible = false,
                    onSaved = { profile = it; applyProgression(it.progression); showNicknameDialog = false }
                )
            }
            else -> {
                when (destination) {
                    MainDestination.CARDS -> CardsScreen(
                        coins = userCoins, deck = selectedDeck, onSaveDeck = { next ->
                            deckStore.save(userId, next)
                            selectedDeck = next.toList()
                        },
                        progress = cardProgress,
                        upgradeCosts = progression?.upgradeCosts ?: defaultUpgradeCosts,
                        upgradeBusy = progressionAction != null,
                        upgradeError = progressionError,
                        onUpgrade = if (progression != null) { card, copies -> runProgression("upgrade", card, copies) } else null
                    )
                    MainDestination.CHEST -> ChestScreen(
                        coins = userCoins,
                        price = progression?.chestCost,
                        busy = progressionAction != null,
                        loot = chestLoot,
                        openingId = chestOpeningId,
                        error = progressionError,
                        onOpen = { runProgression(if (progression == null) "refresh" else "chest") }
                    )
                    MainDestination.HOME -> HomeScreen(
                        userName = profile!!.nickname!!,
                        coins = userCoins,
                        onAttackClick = { if (onlineEnabled) startOnlineMatchmaking() else startLanMatchmaking() },
                        onFriendsClick = { destination = MainDestination.FRIENDS },
                        onTrainingClick = ::startTraining,
                        onlineEnabled = onlineEnabled,
                        onOnlineChanged = { onlineEnabled = it },
                        onDailyGiftClick = if (progression?.daily?.available == true) {
                            { progressionError = null; showDailyGift = true }
                        } else null
                    )
                    MainDestination.FRIENDS -> FriendsScreen(
                        userId = userId,
                        repository = repository,
                        onBack = { destination = MainDestination.HOME },
                        onPlay = { friend, online ->
                            if (online) startOnlineMatchmaking(friend) else startLanMatchmaking(friend)
                        }
                    )
                    MainDestination.PROFILE -> ProfileScreen(
                        userName = profile!!.nickname!!,
                        coins = userCoins,
                        onChangeNickname = {
                            scope.launch {
                                try {
                                    val latest = repository.loadProfile()
                                    profile = latest
                                    applyProgression(latest.progression)
                                    if (latest.changeRemainingMs > 0) showCooldownDialog = true
                                    else showNicknameDialog = true
                                } catch (error: Exception) {
                                    loadError = error.message ?: "No se pudo comprobar el plazo de cambio."
                                }
                            }
                        },
                        onSignOut = onSignOut
                    )
                    MainDestination.MATCHMAKING -> {
                        val arenaMap = sharedMap
                        if (matchmakingStage == MatchmakingStage.STARTED && arenaMap != null) {
                            BattleArenaScreen(
                                map = arenaMap,
                                deck = activeDeck,
                                modeLabel = battleMode.label,
                                playerNumber = opponentNumber,
                                opponentNickname = opponentNickname.orEmpty(),
                                gameState = gameState,
                                matchResult = matchResult,
                                economy = matchEconomy,
                                towerPlacements = towerPlacements,
                                pendingSlotIds = pendingTowerActions.values.toSet(),
                                buildError = towerBuildError,
                                isMatchActive = (gameState?.phase == "IN_MATCH" && !lanPaused),
                                lanPaused = lanPaused,
                                opponentReconnectDeadline = opponentReconnectDeadline,
                                reconnectDeadline = reconnectDeadline,
                                onlineReconnect = battleMode == BattleMode.ONLINE,
                                snapshotReceivedAt = snapshotReceivedAt,
                                rewardsEnabled = battleMode != BattleMode.LOCAL,
                                onBuildTower = ::requestTowerBuild,
                                onDeployTroop = ::requestTroopDeploy,
                                onSellTower = ::requestTowerSale,
                                onSurrender = ::surrender,
                                onReturnHome = ::returnHomeAfterMatch,
                                pendingTroopCards = pendingTroopActions.values.toSet(),
                                onClearBuildError = { towerBuildError = null }
                            )
                        } else {
                            MatchmakingScreen(
                                nickname = profile!!.nickname!!,
                                stage = matchmakingStage,
                                queuePosition = queuePosition,
                                opponentNickname = opponentNickname,
                                playerNumber = opponentNumber,
                                map = arenaMap,
                                countdown = countdown,
                                errorMessage = matchmakingError,
                                showLongSearchNotice = showLongSearchNotice,
                                localNetworkAvailable = localNetworkAvailable,
                                incompatiblePeerSeen = incompatibleLocalPeerSeen,
                                onCancel = ::cancelMatchmaking,
                                training = battleMode == BattleMode.TRAINING,
                                online = battleMode == BattleMode.ONLINE,
                                friendNickname = matchFriend?.nickname,
                                onRetry = when (battleMode) {
                                    BattleMode.LOCAL -> { { startLanMatchmaking(matchFriend) } }
                                    BattleMode.ONLINE -> ::retryOnlineFromError
                                    BattleMode.TRAINING -> ::startTraining
                                },
                                onReturnHome = ::cancelMatchmaking
                            )
                        }
                    }
                }
                if (destination != MainDestination.MATCHMAKING) {
                    FortRushBottomBar(selected = destination, onSelected = {
                        if (destination != it) {
                            progressionError = null
                            destination = it
                        }
                    }, modifier = Modifier.align(Alignment.BottomCenter))
                }
                val daily = progression?.daily
                if (destination == MainDestination.HOME && showDailyGift && daily?.available == true && !showNicknameDialog) {
                    DailyGiftDialog(daily, progressionAction != null, progressionError,
                        onClaim = { runProgression("daily") }, onDismiss = { showDailyGift = false })
                }
                if (showNicknameDialog && profile != null) {
                    NicknameDialog(
                        title = "Cambiar apodo",
                        repository = repository,
                        dismissible = true,
                        onDismiss = { showNicknameDialog = false },
                        onSaved = { profile = it; applyProgression(it.progression); showNicknameDialog = false }
                    )
                }
                if (showCooldownDialog) {
                    NicknameCooldownDialog(
                        remainingMs = profile?.changeRemainingMs ?: 0L,
                        onDismiss = { showCooldownDialog = false }
                    )
                }
            }
        }
    }
}

private fun arenaTowers(state: MatchGameSnapshot, map: MatchMap): List<ArenaTowerPlacement> =
    state.towers.mapNotNull { tower ->
        val slot = map.slotMetadata.firstOrNull { it.id == tower.slotId } ?: return@mapNotNull null
        val kind = when (tower.card) {
            MatchTowerCard.ARROW_TOWER.wireId -> ArenaTowerKind.ARROW
            MatchTowerCard.CANNON_TOWER.wireId -> ArenaTowerKind.CANNON
            MatchTowerCard.FROST_TOWER.wireId -> ArenaTowerKind.FROST
            MatchTowerCard.BALLISTA_TOWER.wireId -> ArenaTowerKind.BALLISTA
            else -> return@mapNotNull null
        }
        ArenaTowerPlacement(tower.ownerPlayerNumber, slot.slotIndex, kind, tower.slotId)
    }

@Composable
private fun NicknameCooldownDialog(remainingMs: Long, onDismiss: () -> Unit) {
    val days = ((remainingMs + 86_400_000L - 1) / 86_400_000L).coerceAtLeast(1)
    org.TheIza.fortrush.ui.components.NicknameNoticeDialog(
        title = "Apodo protegido",
        message = "Podrás cambiar tu apodo dentro de $days ${if (days == 1L) "día" else "días"}.",
        onDismiss = onDismiss
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 840)
@Composable
private fun FortRushAppPreview() { FortRushTheme { Text("FortRush") } }
