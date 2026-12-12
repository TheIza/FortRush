package org.TheIza.fortrush.ui.Screen

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import org.TheIza.fortrush.ui.components.gamePainterResource as painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import org.TheIza.fortrush.R
import org.TheIza.fortrush.data.matchmaking.defaultMatchDeck
import org.TheIza.fortrush.ui.model.battleCardImage
import org.TheIza.fortrush.data.matchmaking.MatchDecoration
import org.TheIza.fortrush.data.matchmaking.MatchEconomySnapshot
import org.TheIza.fortrush.data.matchmaking.MatchGameResult
import org.TheIza.fortrush.data.matchmaking.MatchGameSnapshot
import org.TheIza.fortrush.data.matchmaking.MatchGameTroop
import org.TheIza.fortrush.data.matchmaking.MatchMap
import org.TheIza.fortrush.data.matchmaking.MatchPoint
import org.TheIza.fortrush.data.matchmaking.MatchTroopCard
import org.TheIza.fortrush.data.matchmaking.MatchTowerCard

enum class ArenaTowerKind(val card: MatchTowerCard) {
    ARROW(MatchTowerCard.ARROW_TOWER), CANNON(MatchTowerCard.CANNON_TOWER),
    FROST(MatchTowerCard.FROST_TOWER), BALLISTA(MatchTowerCard.BALLISTA_TOWER)
}

private const val ARENA_TOWER_HEIGHT_FRACTION = 0.16f

data class ArenaTowerPlacement(
    val ownerPlayerNumber: Int,
    val slotIndex: Int,
    val kind: ArenaTowerKind,
    val slotId: String
)

internal fun arenaTowerDrawOrder(
    map: MatchMap,
    placements: List<ArenaTowerPlacement>,
    playerNumber: Int
): List<Pair<ArenaTowerPlacement, MatchPoint>> = placements.mapNotNull { tower ->
    val slots = if (tower.ownerPlayerNumber == 1) map.player1Slots else map.player2Slots
    val point = slots.getOrNull(tower.slotIndex) ?: return@mapNotNull null
    val screenPoint = if (playerNumber == 2) MatchPoint(1f - point.x, 1f - point.y) else point
    tower to screenPoint
}.sortedBy { (_, point) -> point.y }

private data class ArenaSlotVisual(
    val ownerPlayerNumber: Int,
    val slotIndex: Int,
    val point: MatchPoint,
    val id: String
)

private data class ArenaDebugTroopPreview(
    val id: String,
    val card: String,
    val ownerPlayerNumber: Int,
    val pathDistance: Float
)

/** Local visual-only formation; it does not change the authoritative combat simulation. */
internal fun debugTroopPreviewPositions(
    card: MatchTroopCard,
    position: Float,
    totalLength: Float,
    playerNumber: Int
): List<Float> {
    if (!position.isFinite() || !totalLength.isFinite() || totalLength <= 0f || playerNumber !in 1..2) return emptyList()
    val safeHalf = totalLength * 0.475f
    val minPosition = if (playerNumber == 1) 0f else totalLength - safeHalf
    val maxPosition = if (playerNumber == 1) safeHalf else totalLength
    if (position !in minPosition..maxPosition) return emptyList()

    val count = when (card) {
        MatchTroopCard.ESPADACHIN -> 3
        MatchTroopCard.ARIETE -> 1
        else -> 2
    }
    val visualSpacing = 24f
    return List(count) { index ->
        val offset = (index - (count - 1) / 2f) * visualSpacing
        (position + offset).coerceIn(minPosition, maxPosition)
    }
}

/**
 * Shared map geometry is server generated; this screen only scales, rotates, and draws it.
 */
@Composable
fun BattleArenaScreen(
    map: MatchMap,
    playerNumber: Int,
    opponentNickname: String,
    gameState: MatchGameSnapshot? = null,
    matchResult: MatchGameResult? = null,
    destroyedWallOwners: Set<Int> = emptySet(),
    towerPlacements: List<ArenaTowerPlacement> = emptyList(),
    pendingSlotIds: Set<String> = emptySet(),
    economy: MatchEconomySnapshot? = null,
    buildError: String? = null,
    isMatchActive: Boolean = false,
    onBuildTower: (MatchTowerCard, String) -> Boolean = { _, _ -> false },
    onDeployTroop: (MatchTroopCard, Float) -> Boolean = { _, _ -> false },
    onSellTower: (String) -> Boolean = { false },
    onSurrender: () -> Unit = {},
    onReturnHome: () -> Unit = {},
    lanPaused: Boolean = false,
    reconnectDeadline: Long? = null,
    opponentReconnectDeadline: Long? = null,
    onlineReconnect: Boolean = false,
    snapshotReceivedAt: Long? = null,
    rewardsEnabled: Boolean = true,
    pendingTroopCards: Set<String> = emptySet(),
    onClearBuildError: () -> Unit = {},
    isDebugBotMode: Boolean = false,
    onExitDebug: (() -> Unit)? = null,
    deck: List<String> = defaultMatchDeck,
    modeLabel: String? = null
) {
    val opponentPlayerNumber = if (playerNumber == 1) 2 else 1
    var selectedSlotId by remember(map.seed, playerNumber) { mutableStateOf<String?>(null) }
    var selectedTowerCard by remember(map.seed, playerNumber) { mutableStateOf<MatchTowerCard?>(null) }
    var selectedTroopCard by remember(map.seed, playerNumber) { mutableStateOf<MatchTroopCard?>(null) }
    var debugTroopPreviews by remember(map.seed, playerNumber) { mutableStateOf(emptyList<ArenaDebugTroopPreview>()) }
    var draggedTowerCard by remember(map.seed, playerNumber) { mutableStateOf<MatchTowerCard?>(null) }
    var dragPointerRoot by remember(map.seed, playerNumber) { mutableStateOf<Offset?>(null) }
    var dragTargetRoot by remember(map.seed, playerNumber) { mutableStateOf<Offset?>(null) }
    var dragTargetSlotId by remember(map.seed, playerNumber) { mutableStateOf<String?>(null) }
    var dragTargetValid by remember(map.seed, playerNumber) { mutableStateOf(false) }
    var localFeedback by remember(map.seed, playerNumber) { mutableStateOf<String?>(null) }
    val notice = buildError ?: localFeedback
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2_600L)
            localFeedback = null
            onClearBuildError()
        }
    }
    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var arenaCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var blueprintReturn by remember { mutableStateOf<BlueprintReturn?>(null) }
    val returnX = remember { Animatable(0f) }
    val returnY = remember { Animatable(0f) }
    val density = LocalDensity.current
    val economyReceivedAt = remember(economy) { SystemClock.elapsedRealtime() }
    var economyTick by remember(map.seed) { mutableLongStateOf(0L) }
    var clockNow by remember(map.seed) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val motion = remember(map.seed) { ArenaMotionTimeline() }
    val latestSnapshotAtMs = remember(gameState, snapshotReceivedAt) {
        snapshotReceivedAt ?: SystemClock.elapsedRealtime()
    }
    SideEffect { motion.push(gameState, latestSnapshotAtMs, lanPaused) }
    val animationFrame = remember(map.seed) { mutableLongStateOf(0L) }
    var showSurrenderConfirmation by remember(map.seed) { mutableStateOf(false) }
    var destroyButtonSize by remember(map.seed) { mutableStateOf(IntSize.Zero) }
    val freezeLanDisplay = lanPaused || (!rewardsEnabled && gameState?.phase != "IN_MATCH")
    LaunchedEffect(economy, freezeLanDisplay) {
        while (economy != null && !freezeLanDisplay) {
            delay(250)
            economyTick += 1L
        }
    }
    LaunchedEffect(map.seed, gameState?.phase, lanPaused, reconnectDeadline) {
        while ((gameState != null && gameState.phase != "FINISHED" && !lanPaused) || reconnectDeadline != null) {
            clockNow = SystemClock.elapsedRealtime()
            delay(100)
        }
    }
    LaunchedEffect(map.seed, gameState?.phase, lanPaused) {
        if (!lanPaused && (gameState?.phase == "IN_MATCH" || gameState?.phase == "SUDDEN_DEATH")) {
            while (true) {
                withFrameNanos { animationFrame.longValue = it }
            }
        }
    }
    val currentCoins = remember(economy, economyTick, freezeLanDisplay) {
        economy?.coinsAfterElapsed(if (freezeLanDisplay) 0 else SystemClock.elapsedRealtime() - economyReceivedAt) ?: 0
    }
    fun towerCost(card: MatchTowerCard): Int = economy?.balance?.towerCost(card) ?: card.cost
    fun troopCost(card: MatchTroopCard): Int = economy?.balance?.troopCost(card) ?: card.cost
    val maxWallHealth = economy?.balance?.wallHealth ?: 500f
    val maxCastleHealth = economy?.balance?.castleHealth ?: 400f
    val localVitals = if (playerNumber == 1) gameState?.player1 else gameState?.player2
    val opponentVitals = if (playerNumber == 1) gameState?.player2 else gameState?.player1
    val clockAge = if (lanPaused || gameState?.phase != "IN_MATCH") 0L
        else (clockNow - latestSnapshotAtMs).coerceIn(0L, 1_500L)
    val remainingForClock = ((gameState?.remainingMs ?: 240_000L) - clockAge).coerceAtLeast(0L)
    val displayedResult = matchResult ?: gameState?.result
    LaunchedEffect(blueprintReturn) {
        val returning = blueprintReturn ?: return@LaunchedEffect
        returnX.snapTo(returning.from.x)
        returnY.snapTo(returning.from.y)
        coroutineScope {
            launch { returnX.animateTo(returning.to.x, spring(dampingRatio = 0.72f, stiffness = 500f)) }
            launch { returnY.animateTo(returning.to.y, spring(dampingRatio = 0.72f, stiffness = 500f)) }
        }
        blueprintReturn = null
    }

    fun updateDragTarget(card: MatchTowerCard, cardCoordinates: LayoutCoordinates, cardPoint: Offset) {
        val root = rootCoordinates ?: return
        val arena = arenaCoordinates ?: return
        val rootPoint = runCatching { root.localPositionOf(cardCoordinates, cardPoint) }.getOrNull() ?: return
        dragPointerRoot = rootPoint
        val arenaPoint = runCatching { arena.localPositionOf(root, rootPoint) }.getOrNull() ?: return
        val canvasWidth = arena.size.width.toFloat()
        val canvasHeight = arena.size.height.toFloat()
        val boardWidth = minOf(canvasWidth, canvasHeight * 9f / 16f)
        val snapRadius = maxOf(boardWidth * map.slotDiameterFraction * 1.5f, with(density) { 32.dp.toPx() })
        val targets = arenaSlotTargets(map, playerNumber, canvasWidth, canvasHeight, snapRadius)
        val target = pickOwnSlot(MatchPoint(arenaPoint.x, arenaPoint.y), targets, playerNumber)
        dragTargetSlotId = target?.id
        if (target == null) {
            dragTargetRoot = null
            dragTargetValid = false
            return
        }
        val occupied = towerPlacements.any { it.slotId == target.id } || target.id in pendingSlotIds
        val eligibility = assessArenaBuild(
            slotOwnerPlayerNumber = target.ownerPlayerNumber,
            localPlayerNumber = playerNumber,
            isMatchActive = isMatchActive,
            isSlotOccupied = occupied,
            hasEnoughCoins = currentCoins >= towerCost(card)
        )
        dragTargetValid = eligibility.allowed
        dragTargetRoot = runCatching { root.localPositionOf(arena, Offset(target.x, target.y)) }.getOrNull()
    }

    fun tryBuild(card: MatchTowerCard, slotId: String): Boolean {
        val slot = map.slotMetadata.firstOrNull { it.id == slotId }
        val owner = slot?.ownerPlayerNumber ?: when {
            slotId.startsWith("p1-") || slotId.startsWith("player1-") -> 1
            slotId.startsWith("p2-") || slotId.startsWith("player2-") -> 2
            else -> null
        }
        val occupied = towerPlacements.any { it.slotId == slotId } || slotId in pendingSlotIds
        val eligibility = assessArenaBuild(
            slotOwnerPlayerNumber = owner,
            localPlayerNumber = playerNumber,
            isMatchActive = isMatchActive,
            isSlotOccupied = occupied,
            hasEnoughCoins = currentCoins >= towerCost(card)
        )
        if (!eligibility.allowed) {
            localFeedback = when (eligibility.reason) {
                ArenaBuildBlockReason.INVALID_STATE -> "La partida no está en curso."
                ArenaBuildBlockReason.NOT_YOUR_SLOT -> "Solo puedes construir en tus huecos."
                ArenaBuildBlockReason.SLOT_OCCUPIED -> "Ese hueco ya tiene una torre o una construcción pendiente."
                ArenaBuildBlockReason.NOT_ENOUGH_COINS -> "No tienes monedas suficientes para esa torre."
                ArenaBuildBlockReason.ON_COOLDOWN -> "Espera un momento antes de construir otra torre."
                null -> "No se puede construir en ese hueco."
            }
            return false
        }
        if (onBuildTower(card, slotId)) {
            selectedTowerCard = null
            selectedTroopCard = null
            selectedSlotId = null
            localFeedback = null
            return true
        } else {
            localFeedback = "No se pudo enviar la construcción. Comprueba la conexión."
            return false
        }
    }

    fun finishDrag(card: MatchTowerCard, cardCoordinates: LayoutCoordinates) {
        val slotId = dragTargetSlotId
        val droppedOnValidSlot = slotId != null && dragTargetValid
        val submitted = slotId?.takeIf { dragTargetValid }?.let { tryBuild(card, it) } ?: false
        if (!droppedOnValidSlot) {
            localFeedback = when {
                !isMatchActive -> "La partida no está en curso."
                slotId == null -> "Suelta la torre sobre uno de tus huecos."
                towerPlacements.any { it.slotId == slotId } || slotId in pendingSlotIds -> "Ese hueco ya está ocupado."
                currentCoins < towerCost(card) -> "No tienes monedas suficientes para esa torre."
                else -> "No se puede construir en ese hueco."
            }
        }
        if (!submitted) {
            val center = Offset(cardCoordinates.size.width / 2f, cardCoordinates.size.height / 2f)
            val home = rootCoordinates?.let { root -> runCatching { root.localPositionOf(cardCoordinates, center) }.getOrNull() }
            val from = dragTargetRoot ?: dragPointerRoot
            if (from != null && home != null) blueprintReturn = BlueprintReturn(card, from, home)
        }
        draggedTowerCard = null
        dragPointerRoot = null
        dragTargetRoot = null
        dragTargetSlotId = null
        dragTargetValid = false
        selectedTowerCard = null
        selectedTroopCard = null
    }

    fun cancelDrag(card: MatchTowerCard, cardCoordinates: LayoutCoordinates) {
        val center = Offset(cardCoordinates.size.width / 2f, cardCoordinates.size.height / 2f)
        val home = rootCoordinates?.let { root -> runCatching { root.localPositionOf(cardCoordinates, center) }.getOrNull() }
        val from = dragTargetRoot ?: dragPointerRoot
        if (from != null && home != null) blueprintReturn = BlueprintReturn(card, from, home)
        draggedTowerCard = null
        dragPointerRoot = null
        dragTargetRoot = null
        dragTargetSlotId = null
        dragTargetValid = false
        selectedTowerCard = null
        selectedTroopCard = null
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF17232D))
            .onGloballyPositioned { rootCoordinates = it }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            ArenaOpponentStatus(
                nickname = opponentNickname,
                modeLabel = null,
                playerNumber = opponentPlayerNumber,
                castleHealth = opponentVitals?.castleHealth,
                wallHealth = opponentVitals?.wallHealth,
                maxWallHealth = maxWallHealth,
                maxCastleHealth = maxCastleHealth,
                phase = gameState?.phase,
                remainingMs = remainingForClock,
                onExitDebug = if (isDebugBotMode) onExitDebug else null,
                onSurrender = if (!isDebugBotMode && !lanPaused && gameState?.phase == "IN_MATCH") {
                    { showSurrenderConfirmation = true }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )

            ArenaMapCanvas(
                map = map,
                playerNumber = playerNumber,
                motion = motion,
                animationFrame = animationFrame,
                destroyedWallOwners = gameState?.let { state ->
                    buildSet {
                        if (state.player1.wallHealth <= 0f) add(1)
                        if (state.player2.wallHealth <= 0f) add(2)
                    }
                } ?: destroyedWallOwners,
                towerPlacements = towerPlacements,
                pendingSlotIds = pendingSlotIds,
                selectedSlotId = selectedSlotId,
                selectedTowerCard = selectedTowerCard,
                draggedTowerCard = draggedTowerCard,
                selectedTroopCard = selectedTroopCard,
                debugTroopPreviews = debugTroopPreviews,
                dragTargetSlotId = dragTargetSlotId,
                dragTargetValid = dragTargetValid,
                canBuild = isMatchActive,
                coins = currentCoins,
                towerRanges = economy?.balance?.towerRangeFractions.orEmpty(),
                onTapOwnSlot = { slotId ->
                    val card = selectedTowerCard
                    if (towerPlacements.any { it.slotId == slotId && it.ownerPlayerNumber == playerNumber }) {
                        selectedSlotId = if (selectedSlotId == slotId) null else slotId
                        selectedTowerCard = null
                        selectedTroopCard = null
                        localFeedback = null
                    } else if (card != null) {
                        tryBuild(card, slotId)
                        onClearBuildError()
                    } else {
                        selectedSlotId = null
                    }
                },
                onTapPath = { position ->
                    selectedSlotId = null
                    val card = selectedTroopCard
                    if (card == null) {
                        localFeedback = null
                    } else if (pendingTroopCards.contains(card.wireId)) {
                        localFeedback = null
                    } else if (remainingCardCooldown(gameState?.troopCooldownRemainingMs?.get(playerNumber.toString())?.get(card.wireId) ?: 0L, latestSnapshotAtMs, SystemClock.elapsedRealtime()) > 0L) {
                        localFeedback = null
                    } else if (isMatchActive && onDeployTroop(card, position)) {
                        if (isDebugBotMode) {
                            val positions = debugTroopPreviewPositions(card, position, map.pathTotalLength, playerNumber)
                            val firstId = debugTroopPreviews.size
                            debugTroopPreviews = debugTroopPreviews + positions.mapIndexed { index, pathDistance ->
                                ArenaDebugTroopPreview(
                                    id = "debug-${map.seed}-$firstId-$index",
                                    card = card.wireId,
                                    ownerPlayerNumber = playerNumber,
                                    pathDistance = pathDistance
                                )
                            }
                        }
                        selectedTroopCard = null
                        selectedTowerCard = null
                        localFeedback = null
                    } else {
                        localFeedback = "No se pudo desplegar. Comprueba la fase y tus monedas."
                    }
                },
                onInvalidPathTouch = {
                    selectedSlotId = null
                    if (selectedTroopCard != null) localFeedback = "Toca el tramo verde del camino, en tu mitad."
                },
                onPositioned = { arenaCoordinates = it },
                notice = notice,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .semantics {
                        contentDescription = "Arena aleatoria compartida, " +
                            "${map.player1Slots.size + map.player2Slots.size} huecos de torre. " +
                        "Selecciona una tropa y toca el camino en tu mitad para desplegarla. " +
                        "Para torres, toca una carta y luego un hueco propio libre, o mantenla pulsada y arrástrala. " +
                            "Vista del jugador $playerNumber"
                    }
            )

            ArenaCardHand(
                modifier = Modifier.fillMaxWidth(),
                coins = currentCoins,
                incomePerSecond = economy?.incomeRateAfterElapsed(SystemClock.elapsedRealtime() - economyReceivedAt) ?: 5,
                ownWallHealth = localVitals?.wallHealth,
                maxWallHealth = maxWallHealth,
                maxCastleHealth = maxCastleHealth,
                ownCastleHealth = localVitals?.castleHealth,
                phase = gameState?.phase,
                deck = deck,
                towerCosts = MatchTowerCard.entries.associate { it.wireId to towerCost(it) },
                troopCosts = MatchTroopCard.entries.associate { it.wireId to troopCost(it) },
                cooldownFractions = gameState?.troopCooldownRemainingMs?.get(playerNumber.toString()).orEmpty().mapValues { (id, remaining) ->
                    ((remaining - if (lanPaused) 0L else (clockNow - latestSnapshotAtMs).coerceAtLeast(0L)).toFloat() /
                        (economy?.balance?.troopCooldownMs?.get(id) ?: 1L).coerceAtLeast(1L)).coerceIn(0f, 1f)
                },
                unavailableCards = pendingTroopCards,
                selectedTowerCard = selectedTowerCard,
                selectedTroopCard = selectedTroopCard,
                draggedTowerCard = draggedTowerCard,
                onTowerCardTap = { card ->
                    selectedTowerCard = if (selectedTowerCard == card) null else card
                    selectedTroopCard = null
                    selectedSlotId = null
                    localFeedback = null
                    onClearBuildError()
                },
                onTroopCardTap = { card ->
                    selectedTroopCard = if (selectedTroopCard == card) null else card
                    selectedTowerCard = null
                    selectedSlotId = null
                    localFeedback = null
                    onClearBuildError()
                },
                onDragStart = { card, coordinates, point ->
                    selectedTowerCard = null
                    selectedTroopCard = null
                    selectedSlotId = null
                    draggedTowerCard = card
                    updateDragTarget(card, coordinates, point)
                },
                onDragMove = ::updateDragTarget,
                onDragEnd = ::finishDrag,
                onDragCancel = ::cancelDrag
            )
        }

        val activeCard = draggedTowerCard
        val activePosition = if (dragTargetSlotId != null) dragTargetRoot else dragPointerRoot
        if (activeCard != null && activePosition != null) {
            TowerBlueprintOverlay(activeCard, activePosition, dragTargetValid, Modifier.zIndex(2f))
        } else if (blueprintReturn != null) {
            TowerBlueprintOverlay(
                blueprintReturn!!.card,
                Offset(returnX.value, returnY.value),
                isValid = false,
                modifier = Modifier.zIndex(2f)
            )
        }
        val selectedOwnedTower = towerPlacements.firstOrNull {
            it.slotId == selectedSlotId && it.ownerPlayerNumber == playerNumber && it.slotId !in pendingSlotIds
        }
        val root = rootCoordinates
        val arena = arenaCoordinates
        if (selectedOwnedTower != null && isMatchActive && root?.isAttached == true && arena?.isAttached == true) {
            val target = arenaSlotTargets(map, playerNumber, arena.size.width.toFloat(), arena.size.height.toFloat(), 0f)
                .firstOrNull { it.id == selectedOwnedTower.slotId }
            val anchor = target?.let { root.localPositionOf(arena, Offset(it.x, it.y)) }
            if (anchor != null) {
                val gap = with(density) { 26.dp.toPx() }
                Box(
                    Modifier.offset {
                        val width = destroyButtonSize.width
                        val height = destroyButtonSize.height
                        val nextToTower = if (anchor.x + gap + width <= root.size.width) anchor.x + gap
                            else anchor.x - gap - width
                        IntOffset(
                            nextToTower.roundToInt().coerceIn(0, (root.size.width - width).coerceAtLeast(0)),
                            (anchor.y - height / 2f).roundToInt().coerceIn(0, (root.size.height - height).coerceAtLeast(0))
                        )
                    }.onSizeChanged { destroyButtonSize = it }.zIndex(3f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xF01B2633))
                        .border(1.dp, Color(0xFFFFD34F), RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            if (onSellTower(selectedOwnedTower.slotId)) {
                                selectedSlotId = null
                                localFeedback = null
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text("Destruir", color = Color(0xFFFFE27A), fontSize = 14.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        if (gameState?.phase == "SUDDEN_DEATH" && displayedResult == null) {
            Box(Modifier.fillMaxSize().background(Color(0x447F0909)).zIndex(4f), contentAlignment = Alignment.Center) {
                Text("MUERTE SÚBITA", color = Color(0xFFFFE1BB), fontSize = 32.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.background(Color(0xB0801414), RoundedCornerShape(14.dp)).padding(18.dp))
            }
        }
        if (showSurrenderConfirmation) {
            ArenaConfirmPanel(
                title = "¿Rendirse?",
                message = "Tu rival ganará la partida.",
                confirmText = "Rendirse",
                onCancel = { showSurrenderConfirmation = false },
                onConfirm = { showSurrenderConfirmation = false; onSurrender() }
            )
        }
        if (opponentReconnectDeadline != null && displayedResult == null) {
            Text("Se ha perdido la conexión con el enemigo, reconectando…\n" +
                "${((opponentReconnectDeadline - clockNow).coerceAtLeast(0L) + 999L) / 1_000L} s",
                color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 80.dp)
                    .zIndex(5f).background(Color(0xE0202936), RoundedCornerShape(12.dp)).padding(14.dp))
        }
        if (lanPaused && displayedResult == null) {
            Box(
                Modifier.fillMaxSize().zIndex(6f).background(Color(0xAA151A23)).clickable { },
                contentAlignment = Alignment.Center
            ) {
                val seconds = reconnectDeadline?.let { ((it - clockNow).coerceAtLeast(0L) + 999L) / 1_000L }
                Text(
                    when {
                        onlineReconnect && seconds == 0L -> "Comprobando el resultado con el servidor…"
                        onlineReconnect -> "Se perdió la conexión con el servidor\nReconectando… ${seconds ?: 30} s"
                        seconds == null -> "Sincronizando la partida…"
                        else -> "Se ha perdido la conexión con el enemigo, reconectando…\n$seconds s"
                    },
                    color = Color.White, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        displayedResult?.let { result ->
            ArenaResultPanel(result, playerNumber, onReturnHome, rewardsEnabled)
        }
    }
}

private data class BlueprintReturn(val card: MatchTowerCard, val from: Offset, val to: Offset)

@Composable
private fun ArenaOpponentStatus(
    nickname: String,
    modeLabel: String?,
    playerNumber: Int,
    castleHealth: Float?,
    wallHealth: Float?,
    maxWallHealth: Float,
    maxCastleHealth: Float,
    phase: String?,
    remainingMs: Long,
    onExitDebug: (() -> Unit)?,
    onSurrender: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val playerColor = if (playerNumber == 1) Color(0xFF367DD0) else Color(0xFFC74336)
    Row(
        modifier
            .clip(RoundedCornerShape(15.dp))
            .background(Color(0xE91C2734))
            .border(1.dp, Color(0xFF8D9AA5), RoundedCornerShape(15.dp))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(playerColor),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.icono_castillo),
                contentDescription = null,
                modifier = Modifier.size(33.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = nickname.ifBlank { "Jugador" },
                    modifier = Modifier.weight(1f, fill = false),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (modeLabel != null) {
                    Text(modeLabel, Modifier.padding(start = 6.dp), color = Color(0xFFFFDE8A), fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ArenaLifeMeter("Castillo", castleHealth, maxCastleHealth, playerColor, Modifier.weight(1f))
                ArenaLifeMeter(
                    "Muro", wallHealth, maxWallHealth,
                    if ((wallHealth ?: maxWallHealth) > 0f) Color(0xFF65BF79) else Color(0xFFE05C54),
                    Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Image(
            painter = painterResource(R.drawable.icono_tiempo),
            contentDescription = null,
            modifier = Modifier.size(25.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (phase == "SUDDEN_DEATH") "M.S." else {
                val seconds = (remainingMs + 999L) / 1_000L
                "%d:%02d".format(seconds / 60L, seconds % 60L)
            },
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Black
        )
        if (onExitDebug != null) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF43505B))
                    .clickable(role = Role.Button, onClick = onExitDebug)
                    .semantics { contentDescription = "Salir del modo de prueba" },
                contentAlignment = Alignment.Center
            ) {
                Text("×", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
        if (onSurrender != null) {
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF7E3B32))
                    .clickable(role = Role.Button, onClick = onSurrender)
                    .semantics { contentDescription = "Rendirse" },
                contentAlignment = Alignment.Center
            ) {
                Text("⚑", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun ArenaLifeMeter(
    label: String,
    health: Float?,
    maximum: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val current = (health ?: maximum).coerceIn(0f, maximum)
    Column(
        modifier.padding(bottom = 4.dp).semantics {
            contentDescription = "$label ${current.toInt()} de ${maximum.toInt()} de vida"
        }
    ) {
        Text(
            "$label ${current.toInt()}/${maximum.toInt()}",
            color = Color(0xFFE6EAF0), fontSize = 11.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Clip
        )
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color(0xFF151B22))) {
            Box(
                Modifier.fillMaxWidth((current / maximum).coerceIn(0f, 1f))
                    .fillMaxHeight().clip(CircleShape).background(color)
            )
        }
    }
}

@Composable
private fun ArenaConfirmPanel(
    title: String,
    message: String,
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).zIndex(5f),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(0.84f).clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF283647))
                .border(2.dp, Color(0xFFC79A57), RoundedCornerShape(16.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = Color(0xFFFFDF8A), fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text(message, color = Color.White, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ArenaDialogButton("Volver", Color(0xFF76483A), onCancel)
                ArenaDialogButton(confirmText, Color(0xFF9E322B), onConfirm)
            }
        }
    }
}

@Composable
private fun ArenaResultPanel(
    result: MatchGameResult,
    playerNumber: Int,
    onReturnHome: () -> Unit,
    rewardsEnabled: Boolean
) {
    val cancelled = result.reason == "BOTH_DISCONNECTED"
    val title = if (cancelled) "Partida cancelada" else when (result.winnerPlayerNumber) {
        null -> "Empate"
        playerNumber -> "Victoria"
        else -> "Derrota"
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xD9000000)).zIndex(6f),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF273546))
                .border(3.dp, Color(0xFFC79A57), RoundedCornerShape(18.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(title, color = if (result.winnerPlayerNumber == playerNumber) Color(0xFFFFD65C) else Color.White,
                fontSize = 26.sp, fontWeight = FontWeight.Black)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tu castillo: ${healthForPlayer(result, playerNumber).toInt()}",
                    color = Color.White, fontSize = 14.sp)
                Text("Castillo enemigo: ${healthForPlayer(result, 3 - playerNumber).toInt()}",
                    color = Color.White, fontSize = 14.sp)
                Text("Tu muro: ${(if (playerNumber == 1) result.player1WallHealth else result.player2WallHealth).toInt()}", color = Color.White, fontSize = 14.sp)
                Text("Muro enemigo: ${(if (playerNumber == 1) result.player2WallHealth else result.player1WallHealth).toInt()}", color = Color.White, fontSize = 14.sp)
            }
            if (cancelled) {
                Text("Ambos jugadores perdieron la conexión.", color = Color.White, fontSize = 14.sp)
            } else if (rewardsEnabled) when {
                result.profileRewardSettled -> {
                    val reward = result.profileRewardCoins ?: 0
                    Text(
                        if (reward > 0) "+$reward monedas añadidas a tu perfil" else "No has ganado monedas esta vez",
                        color = Color(0xFFFFD66E), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                else -> Text(
                    "Recompensa pendiente de sincronizar",
                    color = Color(0xFFFFD66E), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            ArenaDialogButton("Volver a Inicio", Color(0xFFB87925), onReturnHome)
        }
    }
}

private fun healthForPlayer(result: MatchGameResult, player: Int): Float =
    if (player == 1) result.player1CastleHealth else result.player2CastleHealth

@Composable
private fun ArenaDialogButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(9.dp)).background(color)
            .border(1.dp, Color(0xFFFFD786), RoundedCornerShape(9.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
    }
}

private data class ArenaHandCardModel(
    val imageResource: Int,
    val description: String,
    val towerCard: MatchTowerCard? = null,
    val troopCard: MatchTroopCard? = null
)

@Composable
private fun ArenaCardHand(
    modifier: Modifier = Modifier,
    coins: Int,
    incomePerSecond: Int,
    ownWallHealth: Float?,
    ownCastleHealth: Float?,
    maxWallHealth: Float,
    maxCastleHealth: Float,
    phase: String?,
    deck: List<String>,
    towerCosts: Map<String, Int>,
    troopCosts: Map<String, Int>,
    cooldownFractions: Map<String, Float>,
    unavailableCards: Set<String>,
    selectedTowerCard: MatchTowerCard?,
    selectedTroopCard: MatchTroopCard?,
    draggedTowerCard: MatchTowerCard?,
    onTowerCardTap: (MatchTowerCard) -> Unit,
    onTroopCardTap: (MatchTroopCard) -> Unit,
    onDragStart: (MatchTowerCard, LayoutCoordinates, Offset) -> Unit,
    onDragMove: (MatchTowerCard, LayoutCoordinates, Offset) -> Unit,
    onDragEnd: (MatchTowerCard, LayoutCoordinates) -> Unit,
    onDragCancel: (MatchTowerCard, LayoutCoordinates) -> Unit
) {
    val cards = remember(deck) {
        deck.map { id ->
            val troop = MatchTroopCard.entries.firstOrNull { it.wireId == id }
            val tower = MatchTowerCard.entries.firstOrNull { it.wireId == id }
            ArenaHandCardModel(
                battleCardImage(id), "Carta de ${troop?.displayName ?: tower?.displayName}",
                towerCard = tower, troopCard = troop
            )
        }
    }
    Column(
        modifier
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(Color(0xFF1B2633))
            .border(
                width = 1.dp,
                color = Color(0xFF556574),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
            )
            .padding(top = 5.dp, bottom = 7.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(27.dp)
                .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.moneda),
                contentDescription = "Monedas",
                modifier = Modifier.size(22.dp),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.width(7.dp))
            Text(coins.toString(), color = Color(0xFFFFE27A), fontWeight = FontWeight.Black, fontSize = 16.sp)
            Spacer(Modifier.width(9.dp))
            Text("+$incomePerSecond/s", color = Color(0xFFD4DBE2), fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ArenaLifeMeter(
                "Tu muro", ownWallHealth, maxWallHealth,
                if ((ownWallHealth ?: maxWallHealth) > 0f) Color(0xFF65BF79) else Color(0xFFE05C54),
                Modifier.weight(1f)
            )
            ArenaLifeMeter("Tu castillo", ownCastleHealth, maxCastleHealth, Color(0xFF4E9BFF), Modifier.weight(1f))
        }
        if (phase == "SUDDEN_DEATH") {
            Text(
                "MUERTE SÚBITA",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp),
                color = Color(0xFFFF927B), fontWeight = FontWeight.Black, fontSize = 10.sp,
                maxLines = 1
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            cards.forEach { card ->
                ArenaHandCard(
                    model = card,
                    cooldownFraction = cooldownFractions[card.troopCard?.wireId] ?: 0f,
                    unavailable = card.troopCard?.wireId in unavailableCards || coins < (card.troopCard?.let { troopCosts[it.wireId] } ?: card.towerCard?.let { towerCosts[it.wireId] } ?: 0),
                    modifier = Modifier.weight(1f).aspectRatio(0.72f),
                    price = card.towerCard?.let { towerCosts[it.wireId] }
                        ?: card.troopCard?.let { troopCosts[it.wireId] },
                    selected = (card.towerCard != null && selectedTowerCard == card.towerCard) ||
                        (card.troopCard != null && selectedTroopCard == card.troopCard),
                    isDragging = card.towerCard != null && draggedTowerCard == card.towerCard,
                    onTap = {
                        card.towerCard?.let(onTowerCardTap)
                        card.troopCard?.let(onTroopCardTap)
                    },
                    onDragStart = { tower, coordinates, point -> onDragStart(tower, coordinates, point) },
                    onDragMove = onDragMove,
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragCancel
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArenaHandCard(
    model: ArenaHandCardModel,
    modifier: Modifier,
    price: Int?,
    cooldownFraction: Float,
    unavailable: Boolean,
    selected: Boolean,
    isDragging: Boolean,
    onTap: () -> Unit,
    onDragStart: (MatchTowerCard, LayoutCoordinates, Offset) -> Unit,
    onDragMove: (MatchTowerCard, LayoutCoordinates, Offset) -> Unit,
    onDragEnd: (MatchTowerCard, LayoutCoordinates) -> Unit,
    onDragCancel: (MatchTowerCard, LayoutCoordinates) -> Unit
) {
    var coordinates by remember(model.description) { mutableStateOf<LayoutCoordinates?>(null) }
    val currentCoordinates by rememberUpdatedState(coordinates)
    val currentDragStart by rememberUpdatedState(onDragStart)
    val currentDragMove by rememberUpdatedState(onDragMove)
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    val currentDragCancel by rememberUpdatedState(onDragCancel)
    val cooldownShade by animateFloatAsState(cooldownFraction, tween(100), label = "Recarga de carta")
    val towerCard = model.towerCard
    var cardModifier = modifier.semantics {
            val cardName = towerCard?.displayName ?: model.troopCard?.displayName ?: model.description
            val fallbackCost = towerCard?.cost ?: model.troopCard?.cost ?: 0
            contentDescription = if (model.troopCard != null) {
                "$cardName, cuesta ${price ?: fallbackCost} monedas. Toca para seleccionar y después toca tu mitad del camino."
            } else {
                "$cardName, cuesta ${price ?: fallbackCost} monedas. Toca para seleccionar un hueco propio o mantenla pulsada y arrástrala."
            }
        }
    cardModifier = cardModifier.combinedClickable(role = Role.Button, onClick = onTap)
    if (towerCard != null) {
        cardModifier = cardModifier
            .onGloballyPositioned { coordinates = it }
            .pointerInput(towerCard) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { point -> currentCoordinates?.let { currentDragStart(towerCard, it, point) } },
                    onDrag = { change, _ ->
                        change.consume()
                        currentCoordinates?.let { currentDragMove(towerCard, it, change.position) }
                    },
                    onDragEnd = { currentCoordinates?.let { currentDragEnd(towerCard, it) } },
                    onDragCancel = { currentCoordinates?.let { currentDragCancel(towerCard, it) } }
                )
            }
    }
    Box(cardModifier, contentAlignment = Alignment.Center) {
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .border(2.dp, Color(0xFFFFD34F), RoundedCornerShape(13.dp))
            )
        }
        Image(
            painter = painterResource(R.drawable.marco_carta),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )
        Image(
            painter = painterResource(model.imageResource),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 7.dp, vertical = 9.dp)
                .offset(y = if (towerCard != null) (-8).dp else 0.dp)
                .then(if (isDragging) Modifier.clip(RoundedCornerShape(10.dp)) else Modifier),
            contentScale = ContentScale.Fit
        )
        if (unavailable || cooldownShade > 0f) {
            Canvas(Modifier.fillMaxSize().padding(5.dp).clip(RoundedCornerShape(10.dp)).testTag("cardAvailability-${model.troopCard?.wireId ?: model.towerCard?.wireId}")) {
                if (unavailable) drawRoundRect(Color(0xA0606060), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
                else {
                    val radius = size.maxDimension
                    val sector = Path().apply {
                        moveTo(size.width / 2f, size.height / 2f)
                        arcTo(androidx.compose.ui.geometry.Rect(size.width / 2f - radius, size.height / 2f - radius,
                            size.width / 2f + radius, size.height / 2f + radius), -90f, 360f * cooldownShade, false)
                        close()
                    }
                    drawPath(sector, Color(0xB0606060))
                }
            }
        }
        if (price != null) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = 5.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xE8272116))
                    .border(1.dp, Color(0xFFFFD34F), RoundedCornerShape(7.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(painterResource(R.drawable.moneda), contentDescription = null, modifier = Modifier.size(12.dp))
                Text(price.toString(), color = Color(0xFFFFE27A), fontWeight = FontWeight.Black, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun TowerBlueprintOverlay(card: MatchTowerCard, center: Offset, isValid: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val width = 54.dp
    val height = 74.dp
    val widthPx = with(density) { width.toPx() }
    val heightPx = with(density) { height.toPx() }
    val cardImage = battleCardImage(card.wireId)
    val accent = if (isValid) Color(0xFF57D66B) else Color(0xFFE56A5F)
    Box(
        modifier
            .offset { IntOffset((center.x - widthPx / 2f).roundToInt(), (center.y - heightPx / 2f).roundToInt()) }
            .size(width, height)
            .clip(RoundedCornerShape(10.dp))
            .border(3.dp, accent, RoundedCornerShape(10.dp))
            .background(Color(0xD91A222B))
    ) {
        Image(painterResource(R.drawable.marco_carta), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Image(
            painterResource(cardImage),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(5.dp),
            contentScale = ContentScale.Fit
        )
        Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.16f)))
    }
}

private fun arenaSlotTargets(
    map: MatchMap,
    playerNumber: Int,
    canvasWidth: Float,
    canvasHeight: Float,
    touchRadius: Float
): List<ArenaSlotTarget> {
    val boardWidth = minOf(canvasWidth, canvasHeight * 9f / 16f)
    val boardLeft = (canvasWidth - boardWidth) / 2f
    return buildList {
        listOf(1 to map.player1Slots, 2 to map.player2Slots).forEach { (owner, points) ->
            points.forEachIndexed { index, point ->
                val metadata = map.slotMetadata.firstOrNull { it.ownerPlayerNumber == owner && it.slotIndex == index }
                val id = metadata?.id ?: "${if (owner == 1) "player1" else "player2"}-$index"
                val x = if (playerNumber == 2) 1f - point.x else point.x
                val y = if (playerNumber == 2) 1f - point.y else point.y
                add(ArenaSlotTarget(id, owner, boardLeft + x * boardWidth, y * canvasHeight, touchRadius))
            }
        }
    }
}

private fun pointAtMapDistance(map: MatchMap, station: Float): MatchPoint? {
    val points = map.path
    val cumulative = map.pathCumulativeLengths
    if (points.size < 2 || cumulative.size != points.size || map.pathTotalLength <= 0f) return null
    val distance = station.coerceIn(0f, map.pathTotalLength)
    var low = 1
    var high = points.lastIndex
    while (low < high) {
        val middle = (low + high) ushr 1
        if (cumulative[middle] < distance) low = middle + 1 else high = middle
    }
    val right = low
    val left = right - 1
    val span = (cumulative[right] - cumulative[left]).coerceAtLeast(0.0001f)
    val fraction = ((distance - cumulative[left]) / span).coerceIn(0f, 1f)
    return MatchPoint(
        points[left].x + (points[right].x - points[left].x) * fraction,
        points[left].y + (points[right].y - points[left].y) * fraction
    )
}

private fun pathSectionPoints(map: MatchMap, start: Float, end: Float): List<MatchPoint> {
    if (end <= start || map.pathCumulativeLengths.size != map.path.size) return emptyList()
    return buildList {
        pointAtMapDistance(map, start)?.let { add(it) }
        map.path.forEachIndexed { index, point ->
            val station = map.pathCumulativeLengths[index]
            if (station > start && station < end) add(point)
        }
        pointAtMapDistance(map, end)?.let { add(it) }
    }
}

/** Returns the server's path station only when the touch lies on this player's valid half. */
internal fun pathStationForTouch(
    map: MatchMap,
    tap: Offset,
    playerNumber: Int,
    boardLeft: Float,
    boardWidth: Float,
    boardHeight: Float
): Float? {
    val points = map.path
    val cumulative = map.pathCumulativeLengths
    val total = map.pathTotalLength
    if (points.size < 2 || cumulative.size != points.size || total <= 0f || boardWidth <= 0f || boardHeight <= 0f) return null
    val validStart = if (playerNumber == 1) 0f else total * 0.525f
    val validEnd = if (playerNumber == 1) total * 0.475f else total
    var closestDistanceSquared = Float.POSITIVE_INFINITY
    var closestStation = 0f
    for (index in 0 until points.lastIndex) {
        val segmentStart = cumulative[index]
        val segmentEnd = cumulative[index + 1]
        if (segmentEnd <= segmentStart) continue
        fun screenPoint(fraction: Float): Offset {
            val rawX = points[index].x + (points[index + 1].x - points[index].x) * fraction
            val rawY = points[index].y + (points[index + 1].y - points[index].y) * fraction
            val orientedX = if (playerNumber == 2) 1f - rawX else rawX
            val orientedY = if (playerNumber == 2) 1f - rawY else rawY
            return Offset(boardLeft + orientedX * boardWidth, orientedY * boardHeight)
        }
        val start = screenPoint(0f)
        val end = screenPoint(1f)
        val dx = end.x - start.x
        val dy = end.y - start.y
        val lengthSquared = dx * dx + dy * dy
        val progress = if (lengthSquared <= 0.0001f) 0f else
            (((tap.x - start.x) * dx + (tap.y - start.y) * dy) / lengthSquared).coerceIn(0f, 1f)
        val projectedX = start.x + dx * progress
        val projectedY = start.y + dy * progress
        val distanceSquared = (tap.x - projectedX) * (tap.x - projectedX) + (tap.y - projectedY) * (tap.y - projectedY)
        if (distanceSquared < closestDistanceSquared) {
            closestDistanceSquared = distanceSquared
            closestStation = segmentStart + (segmentEnd - segmentStart) * progress
        }
    }
    val touchRadius = maxOf(boardWidth * map.pathWidthFraction * 0.72f, 24f)
    return closestStation.takeIf {
        closestDistanceSquared <= touchRadius * touchRadius && it >= validStart && it <= validEnd
    }
}


private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTroopSprite(
    sprite: ImageBitmap,
    health: Float,
    maxHealth: Float,
    center: Offset,
    size: Float,
    atlas: Boolean = true,
    strikeOffset: Offset = Offset.Zero
) {
    val frameWidth = if (atlas) (sprite.width / 4).coerceAtLeast(1) else sprite.width
    val frameHeight = if (atlas) (sprite.height / 2).coerceAtLeast(1) else sprite.height
    val scale = size / maxOf(frameWidth, frameHeight)
    val width = (if (atlas) size else frameWidth * scale).roundToInt().coerceAtLeast(1)
    val height = (if (atlas) size else frameHeight * scale).roundToInt().coerceAtLeast(1)
    val left = (center.x - width / 2f).roundToInt()
    val top = (center.y - height / 2f).roundToInt()
    drawImage(
        image = sprite,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(frameWidth, frameHeight),
        dstOffset = IntOffset(left + strikeOffset.x.roundToInt(), top + strikeOffset.y.roundToInt()),
        dstSize = IntSize(width, height)
    )
    val healthRatio = (health / maxHealth).coerceIn(0f, 1f)
    val barWidth = size * 0.72f
    val barHeight = 3.dp.toPx()
    val barTop = top.toFloat() - barHeight - 2.dp.toPx()
    drawRoundRect(Color(0xFF17211B), Offset(center.x - barWidth / 2f, barTop), Size(barWidth, barHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight))
    drawRoundRect(Color(0xFF63DF6D), Offset(center.x - barWidth / 2f, barTop), Size(barWidth * healthRatio, barHeight), cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight))
}

@Composable
private fun ArenaMapCanvas(
    map: MatchMap,
    playerNumber: Int,
    motion: ArenaMotionTimeline,
    animationFrame: State<Long>,
    destroyedWallOwners: Set<Int>,
    towerPlacements: List<ArenaTowerPlacement>,
    pendingSlotIds: Set<String>,
    selectedSlotId: String?,
    selectedTowerCard: MatchTowerCard?,
    draggedTowerCard: MatchTowerCard?,
    selectedTroopCard: MatchTroopCard?,
    debugTroopPreviews: List<ArenaDebugTroopPreview>,
    dragTargetSlotId: String?,
    dragTargetValid: Boolean,
    canBuild: Boolean,
    coins: Int,
    towerRanges: Map<String, Float>,
    onTapOwnSlot: (String) -> Unit,
    onTapPath: (Float) -> Unit,
    onInvalidPathTouch: () -> Unit,
    onPositioned: (LayoutCoordinates) -> Unit,
    notice: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val swordsmanSprite = remember(context) {
        BitmapFactory.decodeResource(context.resources, R.drawable.espadachin_animaciones, BitmapFactory.Options().apply { inSampleSize = 2 }).asImageBitmap()
    }
    val escuderoSprite = remember(context) {
        BitmapFactory.decodeResource(context.resources, R.drawable.escudero_animaciones, BitmapFactory.Options().apply { inSampleSize = 2 }).asImageBitmap()
    }
    val ramSprite = remember(context) { BitmapFactory.decodeResource(context.resources, R.drawable.carta_ariete).asImageBitmap() }
    val scoutSprite = remember(context) { BitmapFactory.decodeResource(context.resources, R.drawable.carta_exploradores).asImageBitmap() }
    val grass = painterResource(R.drawable.cesped)
    val treeOne = painterResource(R.drawable.arbol_01)
    val treeTwo = painterResource(R.drawable.arbol_02)
    val bushOne = painterResource(R.drawable.arbusto_01)
    val bushTwo = painterResource(R.drawable.arbusto_02)
    val rockOne = painterResource(R.drawable.rocas_01)
    val rockTwo = painterResource(R.drawable.rocas_02)
    val pad = painterResource(R.drawable.plataforma_torre)
    val wallSegment = remember(context) {
        val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.muro_tramo_limpio,
            BitmapFactory.Options().apply { inSampleSize = 2 }).asImageBitmap()
        // The decorative PNG has transparent margins at both ends.
        val inset = (bitmap.width * 0.057f).roundToInt()
        BitmapPainter(bitmap, IntOffset(inset, 0), IntSize(bitmap.width - 2 * inset, bitmap.height))
    }
    val intactGate = painterResource(R.drawable.muro_puerta_intacto_v2)
    val destroyedGate = painterResource(R.drawable.muro_puerta_destruido_v2)
    val blueCastle = painterResource(R.drawable.castillo_azul)
    val redCastle = painterResource(R.drawable.castillo_rojo)
    val resources = context.resources
    val blueArrow = remember(resources) {
        arenaTowerPainter(resources, R.drawable.torre_flechas_azul, IntOffset(133, 46), IntSize(855, 1317))
    }
    val redArrow = remember(resources) {
        arenaTowerPainter(resources, R.drawable.torre_flechas_roja, IntOffset(130, 43), IntSize(848, 1314))
    }
    val blueCannon = remember(resources) {
        arenaTowerPainter(resources, R.drawable.torre_canon_azul, IntOffset(90, 64), IntSize(941, 1283))
    }
    val redCannon = remember(resources) {
        arenaTowerPainter(resources, R.drawable.torre_canon_roja, IntOffset(87, 59), IntSize(945, 1289))
    }
    val frost = remember(resources) { arenaTowerPainter(resources, R.drawable.carta_torre_escarcha) }
    val ballista = remember(resources) { arenaTowerPainter(resources, R.drawable.carta_balista) }
    val orderedTowers = remember(map, towerPlacements, playerNumber) {
        arenaTowerDrawOrder(map, towerPlacements, playerNumber)
    }
    val slotVisuals = remember(map) { buildList {
        map.player1Slots.forEachIndexed { index, point ->
            val metadata = map.slotMetadata.firstOrNull { it.ownerPlayerNumber == 1 && it.slotIndex == index }
            add(ArenaSlotVisual(1, index, point, metadata?.id ?: "player1-$index"))
        }
        map.player2Slots.forEachIndexed { index, point ->
            val metadata = map.slotMetadata.firstOrNull { it.ownerPlayerNumber == 2 && it.slotIndex == index }
            add(ArenaSlotVisual(2, index, point, metadata?.id ?: "player2-$index"))
        }
    }

    }
    val currentOnTapOwnSlot by rememberUpdatedState(onTapOwnSlot)
    val currentOnTapPath by rememberUpdatedState(onTapPath)
    val currentOnInvalidPathTouch by rememberUpdatedState(onInvalidPathTouch)
    val troopSelected by rememberUpdatedState(selectedTroopCard != null)

    val terrain = remember(map, playerNumber, grass, treeOne, treeTwo, bushOne, bushTwo, rockOne, rockTwo) {
        Modifier.drawWithCache {
            cacheArenaRaster {
                val canvasSize = size
                with(grass) { draw(size = canvasSize) }
                val boardWidth = minOf(size.width, size.height * 9f / 16f)
                val boardLeft = (size.width - boardWidth) / 2f
                fun oriented(point: MatchPoint): Offset {
                    val x = if (playerNumber == 2) 1f - point.x else point.x
                    val y = if (playerNumber == 2) 1f - point.y else point.y
                    return Offset(boardLeft + x * boardWidth, y * size.height)
                }
                // Decorative art is behind the road, pads, gates, and castles.
                map.decorations.sortedBy { it.point.y }.forEach { decoration ->
                    val center = oriented(decoration.point)
                    if (decoration.kind == "flower") {
                        val variant = ((decoration.point.x * 997f + decoration.point.y * 619f).toInt() and 1) == 0
                        drawArenaFlower(center, boardWidth * 0.018f * decoration.scale, variant)
                        return@forEach
                    }
                    val painter = decorationPainter(
                        decoration = decoration,
                        treeOne = treeOne,
                        treeTwo = treeTwo,
                        bushOne = bushOne,
                        bushTwo = bushTwo,
                        rockOne = rockOne,
                        rockTwo = rockTwo
                    )
                    val baseWidth = when (decoration.kind) {
                        "tree" -> boardWidth * 0.14f
                        "bush" -> boardWidth * 0.10f
                        else -> boardWidth * 0.08f
                    }
                    val width = baseWidth * decoration.scale.coerceIn(0.5f, 1.5f)
                    val aspect = painterAspect(painter)
                    drawCenteredPainter(painter, center, width, width / aspect)
                }
                val road = Path().apply {
                    map.path.forEachIndexed { index, point ->
                        val position = oriented(point)
                        if (index == 0) moveTo(position.x, position.y) else lineTo(position.x, position.y)
                    }
                }
                val roadWidth = boardWidth * map.pathWidthFraction.coerceIn(0.04f, 0.15f)
                drawPath(
                    path = road,
                    color = Color(0x553A2B20),
                    style = Stroke(
                        width = roadWidth * 1.30f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = road,
                    color = Color(0xFF60452B),
                    style = Stroke(
                        width = roadWidth * 1.14f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = road,
                    color = Color(0xFFC38C4D),
                    style = Stroke(
                        width = roadWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                drawPath(
                    path = road,
                    color = Color(0xFFD4A361),
                    style = Stroke(
                        width = roadWidth * 0.77f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
    Box(modifier) {
    Box(Modifier.fillMaxSize().then(terrain))
    Canvas(
        Modifier.fillMaxSize()
            .onGloballyPositioned(onPositioned)
            .pointerInput(map.seed, playerNumber) {
            detectTapGestures { tap ->
                val boardWidth = minOf(size.width.toFloat(), size.height * 9f / 16f)
                val station = pathStationForTouch(
                    map, tap, playerNumber, (size.width - boardWidth) / 2f, boardWidth, size.height.toFloat()
                )
                if (troopSelected && station != null) {
                    currentOnTapPath(station)
                    return@detectTapGestures
                }
                val hitRadius = maxOf(boardWidth * map.slotDiameterFraction * 0.72f, 24.dp.toPx())
                val hitTargets = arenaSlotTargets(map, playerNumber, size.width.toFloat(), size.height.toFloat(), hitRadius)
                val selected = pickOwnSlot(MatchPoint(tap.x, tap.y), hitTargets, playerNumber)
                if (selected != null) currentOnTapOwnSlot(selected.id)
                else if (station != null) currentOnTapPath(station)
                else currentOnInvalidPathTouch()
            }
        }
    ) {
        val boardWidth = minOf(size.width, size.height * 9f / 16f)
        val boardLeft = (size.width - boardWidth) / 2f
        val boardHeight = size.height

        fun oriented(point: MatchPoint): Offset {
            val x = if (playerNumber == 2) 1f - point.x else point.x
            val y = if (playerNumber == 2) 1f - point.y else point.y
            return Offset(boardLeft + x * boardWidth, y * boardHeight)
        }

        val roadWidth = boardWidth * map.pathWidthFraction.coerceIn(0.04f, 0.15f)

        if (selectedTroopCard != null && map.pathTotalLength > 0f) {
            val ownStart = if (playerNumber == 1) 0f else map.pathTotalLength * 0.525f
            val ownEnd = if (playerNumber == 1) map.pathTotalLength * 0.475f else map.pathTotalLength
            val validPath = Path().apply {
                pathSectionPoints(map, ownStart, ownEnd).forEachIndexed { index, point ->
                    val position = oriented(point)
                    if (index == 0) moveTo(position.x, position.y) else lineTo(position.x, position.y)
                }
            }
            drawPath(validPath, Color(0xB839D06A), style = Stroke(
                width = roadWidth * 1.18f, cap = StrokeCap.Round, join = StrokeJoin.Round
            ))
            val forbiddenPath = Path().apply {
                val forbiddenStart = if (playerNumber == 1) ownEnd else 0f
                val forbiddenEnd = if (playerNumber == 1) map.pathTotalLength else ownStart
                pathSectionPoints(map, forbiddenStart, forbiddenEnd)
                    .forEachIndexed { index, point ->
                        val position = oriented(point)
                        if (index == 0) moveTo(position.x, position.y) else lineTo(position.x, position.y)
                    }
            }
            drawPath(forbiddenPath, Color(0xCCDC5651), style = Stroke(
                width = roadWidth * 1.12f, cap = StrokeCap.Round, join = StrokeJoin.Round
            ))
        }

        slotVisuals.forEach { slot ->
            val center = oriented(slot.point)
            val ownerColor = if (slot.ownerPlayerNumber == 1) Color(0xFF59A3FF) else Color(0xFFF47766)
            val padWidth = boardWidth * map.slotDiameterFraction
            val towerInSlot = towerPlacements.any { it.slotId == slot.id && it.ownerPlayerNumber == playerNumber }
            val isTarget = slot.id == dragTargetSlotId
            val activeTowerCard = draggedTowerCard ?: selectedTowerCard
            val slotIsOccupiedOrPending = towerPlacements.any { it.slotId == slot.id } || slot.id in pendingSlotIds
            val selectedTower = towerPlacements.firstOrNull { it.slotId == slot.id && it.ownerPlayerNumber == playerNumber }
            val selectedTowerCardKind = selectedTower?.kind?.card
            val rangeCard = if (isTarget) activeTowerCard ?: selectedTowerCardKind else selectedTowerCardKind ?: activeTowerCard
            val rangeFraction = towerRanges[rangeCard?.wireId] ?: when (rangeCard) {
                MatchTowerCard.CANNON_TOWER, MatchTowerCard.FROST_TOWER -> map.towerRangeFraction * 0.8f
                MatchTowerCard.BALLISTA_TOWER -> map.towerRangeFraction * 0.92f
                else -> map.towerRangeFraction
            }
            if (slot.ownerPlayerNumber == playerNumber && slot.id == selectedSlotId && towerInSlot && rangeFraction > 0f) {
                val rangeRadius = boardWidth * rangeFraction
                drawCircle(ownerColor.copy(alpha = 0.10f), rangeRadius, center)
                drawCircle(ownerColor.copy(alpha = 0.88f), rangeRadius, center, style = Stroke(width = 2.dp.toPx()))
            }
            if (slot.ownerPlayerNumber == playerNumber && isTarget && activeTowerCard != null && rangeFraction > 0f) {
                val rangeRadius = boardWidth * rangeFraction
                val rangeColor = if (dragTargetValid) Color(0xFF62D877) else Color(0xFFE56A5F)
                drawCircle(rangeColor.copy(alpha = 0.08f), rangeRadius, center)
                drawCircle(rangeColor.copy(alpha = 0.72f), rangeRadius, center, style = Stroke(width = 2.dp.toPx()))
            }
            if (slot.ownerPlayerNumber == playerNumber && activeTowerCard != null) {
                val isFree = !slotIsOccupiedOrPending
                val affordable = coins >= activeTowerCard.cost
                val normalColor = when {
                    isTarget -> if (dragTargetValid) Color(0xFF50D76B) else Color(0xFFE56A5F)
                    isFree && canBuild && affordable -> Color(0xFF50D76B)
                    isFree -> Color(0xFF9AA3AA)
                    else -> Color(0xFF78828A)
                }
                if (isFree || isTarget) {
                    drawCircle(normalColor.copy(alpha = 0.19f), padWidth * 0.78f, center)
                    drawCircle(normalColor, padWidth * 0.76f, center, style = Stroke(width = 3.dp.toPx()))
                }
            } else if (slot.ownerPlayerNumber == playerNumber && slot.id in pendingSlotIds) {
                drawCircle(Color(0xFFFFC54E), padWidth * 0.75f, center, style = Stroke(width = 3.dp.toPx()))
            }
            drawCenteredPainter(pad, center, padWidth, padWidth / painterAspect(pad))
            drawCircle(ownerColor, padWidth * 0.53f, center, style = Stroke(width = 2.5.dp.toPx()))
        }


    }

    val structures = remember(map, playerNumber, destroyedWallOwners, wallSegment,
        intactGate, destroyedGate, blueCastle, redCastle) {
        Modifier.drawWithCache {
            cacheArenaRaster {
                val boardWidth = minOf(size.width, size.height * 9f / 16f)
                val boardLeft = (size.width - boardWidth) / 2f
                fun oriented(point: MatchPoint): Offset {
                    val x = if (playerNumber == 2) 1f - point.x else point.x
                    val y = if (playerNumber == 2) 1f - point.y else point.y
                    return Offset(boardLeft + x * boardWidth, y * size.height)
                }
                val castleSize = boardWidth * 0.22f
                val localCastle = if (playerNumber == 1) blueCastle else redCastle
                val localCastlePoint = if (playerNumber == 1) map.player1Castle else map.player2Castle
                val opponentCastle = if (playerNumber == 1) redCastle else blueCastle
                val opponentCastlePoint = if (playerNumber == 1) map.player2Castle else map.player1Castle
                drawCenteredPainter(opponentCastle, oriented(opponentCastlePoint), castleSize, castleSize)
                drawContinuousWall(
                    center = oriented(map.player1WallGate),
                    canvasWidth = size.width,
                    wallHeight = boardWidth * 0.115f,
                    gateWidth = boardWidth * 0.19f,
                    segment = wallSegment,
                    gate = if (1 in destroyedWallOwners) destroyedGate else intactGate
                )
                drawContinuousWall(
                    center = oriented(map.player2WallGate),
                    canvasWidth = size.width,
                    wallHeight = boardWidth * 0.115f,
                    gateWidth = boardWidth * 0.19f,
                    segment = wallSegment,
                    gate = if (2 in destroyedWallOwners) destroyedGate else intactGate
                )
                drawCenteredPainter(localCastle, oriented(localCastlePoint), castleSize, castleSize)
            }
        }
    }
    Box(Modifier.fillMaxSize().then(structures))

    Canvas(Modifier.fillMaxSize()) {
        val boardWidth = minOf(size.width, size.height * 9f / 16f)
        val boardLeft = (size.width - boardWidth) / 2f
        val towerHeight = boardWidth * ARENA_TOWER_HEIGHT_FRACTION
        for ((tower, point) in orderedTowers) {
            val painter = when (tower.kind) {
                ArenaTowerKind.ARROW -> if (tower.ownerPlayerNumber == 1) blueArrow else redArrow
                ArenaTowerKind.CANNON -> if (tower.ownerPlayerNumber == 1) blueCannon else redCannon
                ArenaTowerKind.FROST -> frost
                ArenaTowerKind.BALLISTA -> ballista
            }
            val center = Offset(boardLeft + point.x * boardWidth, point.y * size.height)
            val towerWidth = towerHeight * painterAspect(painter)
            if (tower.kind == ArenaTowerKind.FROST || tower.kind == ArenaTowerKind.BALLISTA) {
                val team = if (tower.ownerPlayerNumber == 1) Color(0xFF59A3FF) else Color(0xFFF47766)
                drawCircle(team, towerWidth * 0.49f, center, style = Stroke(2.dp.toPx()))
            }
            // Anchor the center of the ground footprint to the slot, below the sprite midpoint.
            val baseX = when (tower.kind) {
                ArenaTowerKind.ARROW -> 0.48f
                ArenaTowerKind.BALLISTA -> 0.54f
                else -> 0.50f
            }
            val imageCenter = center + Offset(
                towerWidth * (0.50f - baseX),
                towerHeight * (0.50f - 0.90f)
            )
            drawCenteredPainter(painter, imageCenter, towerWidth, towerHeight)
        }
    }

    Canvas(Modifier.fillMaxSize().zIndex(1f).testTag("arenaEntities")) {
        animationFrame.value
        val boardWidth = minOf(size.width, size.height * 9f / 16f)
        val boardLeft = (size.width - boardWidth) / 2f
        fun oriented(point: MatchPoint): Offset {
            val x = if (playerNumber == 2) 1f - point.x else point.x
            val y = if (playerNumber == 2) 1f - point.y else point.y
            return Offset(boardLeft + x * boardWidth, y * size.height)
        }

        val frame = motion.frame(SystemClock.elapsedRealtime())
        val fraction = frame?.fraction ?: 1f
        frame?.latest?.snapshot?.troops?.forEach { current ->
            val troop = frame.after.troopsById[current.id] ?: current
            val prior = frame.before.troopsById[troop.id]
            val start = prior?.pathDistance
            val end = troop.pathDistance
            val point = if (start != null && end != null && fraction < 1f) {
                pointAtMapDistance(map, start + (end - start) * fraction) ?: troop.point
            } else troop.point
            val health = prior?.let { it.health + (troop.health - it.health) * fraction } ?: troop.health
            val center = oriented(point)
            val ownerColor = if (troop.ownerPlayerNumber == 1) Color(0xFF4E9BFF) else Color(0xFFFF6759)
            drawCircle(Color(0x8E101820), boardWidth * 0.056f, Offset(center.x, center.y + boardWidth * 0.032f))
            drawCircle(ownerColor, boardWidth * 0.048f, center)
            drawCircle(Color(0xFF1D2733), boardWidth * 0.048f, center, style = Stroke(width = 1.5.dp.toPx()))
            val sprite = when (troop.card) {
                MatchTroopCard.ESCUDERO.wireId -> escuderoSprite
                MatchTroopCard.ARIETE.wireId -> ramSprite
                MatchTroopCard.EXPLORADORES.wireId -> scoutSprite
                else -> swordsmanSprite
            }
            val attackTime = troop.lastAttackAtElapsedMs?.takeIf { it <= frame.elapsedMs }
                ?: prior?.lastAttackAtElapsedMs
            val attackAge = attackTime?.let { frame.elapsedMs - it }
            val direction = if (attackAge != null && attackAge in 0L..<280L && end != null) {
                val forward = if (troop.ownerPlayerNumber == 1) 1f else -1f
                val ahead = pointAtMapDistance(map, (end + forward * map.pathTotalLength * 0.012f)
                    .coerceIn(0f, map.pathTotalLength))
                val vector = ahead?.let { oriented(it) - oriented(troop.point) } ?: Offset.Zero
                val length = vector.getDistance()
                if (length > 0.01f) vector / length else Offset.Zero
            } else Offset.Zero
            val strike = if (direction != Offset.Zero && attackAge != null) {
                direction * (boardWidth * 0.022f * (1f - attackAge / 280f))
            } else Offset.Zero
            drawTroopSprite(sprite, health, troop.maxHealth, center, boardWidth * 0.105f,
                atlas = sprite !== ramSprite && sprite !== scoutSprite, strikeOffset = strike)
            if (direction != Offset.Zero && attackAge != null) {
                val impact = center + direction * (boardWidth * 0.058f)
                val cross = Offset(-direction.y, direction.x) * (boardWidth * 0.014f)
                val sweep = direction * (boardWidth * 0.012f)
                val opacity = (1f - attackAge / 280f).coerceIn(0f, 1f)
                drawLine(Color(0xFFFFD477).copy(alpha = opacity), impact - cross - sweep,
                    impact + cross + sweep, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xFFFFF3C9).copy(alpha = opacity), impact - cross * 0.55f,
                    impact + cross * 0.55f + sweep, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        debugTroopPreviews.forEach { preview ->
            val point = pointAtMapDistance(map, preview.pathDistance) ?: return@forEach
            val center = oriented(point)
            val health = if (preview.card == MatchTroopCard.ESCUDERO.wireId) 110f else 60f
            val ownerColor = if (preview.ownerPlayerNumber == 1) Color(0xFF4E9BFF) else Color(0xFFFF6759)
            drawCircle(Color(0x8E101820), boardWidth * 0.056f, Offset(center.x, center.y + boardWidth * 0.032f))
            drawCircle(ownerColor, boardWidth * 0.048f, center)
            drawCircle(Color(0xFF1D2733), boardWidth * 0.048f, center, style = Stroke(width = 1.5.dp.toPx()))
            val sprite = if (preview.card == MatchTroopCard.ESCUDERO.wireId) escuderoSprite else swordsmanSprite
            drawTroopSprite(sprite, health, health, center, boardWidth * 0.105f)
        }
        frame?.latest?.snapshot?.projectiles?.forEach { current ->
            val projectile = frame.after.projectilesById[current.id] ?: current
            val start = oriented(projectile.from)
            val end = oriented(projectile.to)
            val priorProgress = frame.before.projectilesById[projectile.id]?.progress
            val progress = if (priorProgress == null) projectile.progress
                else (priorProgress + (projectile.progress - priorProgress) * fraction).coerceIn(0f, 1f)
            val x = start.x + (end.x - start.x) * progress
            val y = start.y + (end.y - start.y) * progress
            val color = when (projectile.card) {
                MatchTowerCard.FROST_TOWER.wireId -> Color(0xFF8AEBFF)
                MatchTowerCard.CANNON_TOWER.wireId -> Color(0xFFFF7C34)
                else -> Color(0xFFFFE58B)
            }
            drawCircle(color, boardWidth * 0.012f, Offset(x, y))
            drawCircle(Color.White.copy(alpha = 0.75f), boardWidth * 0.005f, Offset(x, y))
        }
    }
    if (notice != null) {
        Text(
            text = notice,
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0xF11B2633))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            color = Color(0xFFFFE6A3), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
    }
}

private fun decorationPainter(
    decoration: MatchDecoration,
    treeOne: Painter,
    treeTwo: Painter,
    bushOne: Painter,
    bushTwo: Painter,
    rockOne: Painter,
    rockTwo: Painter
): Painter {
    val variant = ((decoration.point.x * 997f + decoration.point.y * 619f).toInt() and 1) == 0
    return when (decoration.kind) {
        "tree" -> if (variant) treeOne else treeTwo
        "bush" -> if (variant) bushOne else bushTwo
        else -> if (variant) rockOne else rockTwo
    }
}

private fun DrawScope.drawArenaFlower(center: Offset, size: Float, variant: Boolean) {
    val petalColor = if (variant) Color(0xFFFFD978) else Color(0xFFFF91A8)
    val petalOffset = size * 0.34f
    val petalRadius = size * 0.24f
    listOf(
        Offset(-petalOffset, 0f),
        Offset(petalOffset, 0f),
        Offset(0f, -petalOffset),
        Offset(0f, petalOffset)
    ).forEach { offset ->
        drawCircle(petalColor, petalRadius, Offset(center.x + offset.x, center.y + offset.y))
    }
    drawCircle(Color(0xFF70452A), size * 0.16f, center)
}

/** Rasterize the largely static art once instead of replaying every sprite each frame. */
private fun CacheDrawScope.cacheArenaRaster(paint: DrawScope.() -> Unit): DrawResult {
    val logicalSize = size
    if (logicalSize.width < 1f || logicalSize.height < 1f) return onDrawBehind {}
    val scale = minOf(1f, 720f / logicalSize.width)
    val width = (logicalSize.width * scale).roundToInt().coerceAtLeast(1)
    val height = (logicalSize.height * scale).roundToInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(width, height)
    try {
        CanvasDrawScope().draw(this, layoutDirection, GraphicsCanvas(bitmap), logicalSize) {
            withTransform({
                scale(width / logicalSize.width, height / logicalSize.height, Offset.Zero)
            }, paint)
        }
    } catch (_: IllegalArgumentException) {
        // Some Android images can only be drawn by a hardware canvas.
        val layer = obtainGraphicsLayer()
        layer.record { paint() }
        return onDrawBehind { drawLayer(layer) }
    }
    val screen = IntSize(logicalSize.width.roundToInt(), logicalSize.height.roundToInt())
    return onDrawBehind { drawImage(bitmap, dstSize = screen) }
}

private fun arenaTowerPainter(
    resources: Resources,
    resource: Int,
    sourceOffset: IntOffset = IntOffset.Zero,
    sourceSize: IntSize? = null
): BitmapPainter {
    val bitmap = BitmapFactory.decodeResource(resources, resource).asImageBitmap()
    // The full-size team sprites have transparent margins, so center their visible crop.
    return BitmapPainter(
        bitmap, sourceOffset, sourceSize ?: IntSize(bitmap.width, bitmap.height),
        filterQuality = FilterQuality.High
    )
}

private fun painterAspect(painter: Painter): Float {
    val intrinsic = painter.intrinsicSize
    return if (intrinsic.width.isFinite() && intrinsic.height.isFinite() && intrinsic.height > 0f) {
        intrinsic.width / intrinsic.height
    } else {
        1f
    }
}

private fun DrawScope.drawContinuousWall(
    center: Offset,
    canvasWidth: Float,
    wallHeight: Float,
    gateWidth: Float,
    segment: Painter,
    gate: Painter
) {
    // Wings meet the stone jambs. The opening stays clear in both gate states.
    val halfOpening = gateWidth * 0.33f
    val leftEdge = center.x - halfOpening
    val rightEdge = center.x + halfOpening
    val tileWidth = wallHeight * painterAspect(segment)
    val overlap = 1.dp.toPx()
    val step = (tileWidth - overlap).coerceAtLeast(1f)
    clipRect(right = leftEdge) {
        var edge = leftEdge
        while (edge > 0) {
            drawCenteredPainter(segment, Offset(edge - tileWidth / 2f, center.y), tileWidth, wallHeight)
            edge -= step
        }
    }
    clipRect(left = rightEdge, right = canvasWidth) {
        var edge = rightEdge
        while (edge < canvasWidth) {
            drawCenteredPainter(segment, Offset(edge + tileWidth / 2f, center.y), tileWidth, wallHeight)
            edge += step
        }
    }
    drawCenteredPainter(gate, center, gateWidth, gateWidth / painterAspect(gate))
}
private fun DrawScope.drawCenteredPainter(
    painter: Painter,
    center: Offset,
    width: Float,
    height: Float
) {
    val left = center.x - width / 2f
    val top = center.y - height / 2f
    withTransform({
        translate(left = left, top = top)
    }) {
        with(painter) {
            draw(size = Size(width, height))
        }
    }
}
