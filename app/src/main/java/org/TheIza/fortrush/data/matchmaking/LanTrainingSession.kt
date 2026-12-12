package org.TheIza.fortrush.data.matchmaking

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

internal class LanTrainingSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val deck: List<String> = defaultMatchDeck,
    private val cardLevels: Map<String, Int> = emptyMap(),
    private val resultStore: org.TheIza.fortrush.data.nickname.SoloRewardsStore? = null,
    private val onEvent: (LanMatchmakingEvent) -> Unit
) {
    private val actions = Channel<JSONObject>(32)
    private val canPlay = AtomicBoolean(false)
    private var job: Job? = null
    private var delivery: Job? = null
    private val latestBattle = kotlinx.coroutines.flow.MutableStateFlow<LanMatchmakingEvent.Battle?>(null)

    fun start() {
        if (job != null) return
        delivery = scope.launch { latestBattle.collect { if (it != null) onEvent(it) } }
        val host = LanBattleHost(context.applicationContext, UUID.randomUUID().toString(), actions, canPlay,
            AtomicBoolean(true), deck, trainingMatchDeck, cardLevels, emptyMap()) { event ->
            if (event is LanMatchmakingEvent.SoloFinished) resultStore?.save(event.proof)
            if (event is LanMatchmakingEvent.Battle) latestBattle.value = event else onEvent(event)
        }
        job = scope.launch(Dispatchers.Default) {
            try {
                host.run(null, counting = { onEvent(LanMatchmakingEvent.Countdown(it)) }, onStarted = {})
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("FortRushLAN", "No se pudo ejecutar el entrenamiento", error)
                onEvent(LanMatchmakingEvent.Failure("No se pudo preparar el campo de entrenamiento."))
            }
        }
    }

    fun action(kind: String, card: String? = null, slotId: String? = null, position: Float? = null): String? {
        if (!canPlay.get()) return null
        val id = UUID.randomUUID().toString()
        val command = JSONObject().put("type", "battle.action").put("kind", kind).put("actionId", id)
            .put("card", card).put("slotId", slotId).put("position", position)
        return id.takeIf { actions.trySend(command).isSuccess }
    }

    fun close() {
        canPlay.set(false)
        job?.cancel()
        delivery?.cancel()
        actions.close()
    }
}

/** Chooses actions for player 2. The shared engine validates and applies them. */
internal class TrainingBot(
    private val map: MatchMap,
    private val balance: MatchBalanceConfig,
    deck: List<String>
) {
    constructor(setup: JSONObject) : this(
        requireNotNull(setup.optJSONObject("map")?.let(::parseMap)),
        requireNotNull(setup.matchBalanceConfig()),
        requireNotNull(setup.getJSONArray("decks").getJSONArray(1).matchDeck())
    )

    private val troopCards = deck.mapNotNull { id -> MatchTroopCard.entries.firstOrNull { it.wireId == id } }
    private val towerCards = deck.mapNotNull { id -> MatchTowerCard.entries.firstOrNull { it.wireId == id } }
    private val ownedSlots = map.slotMetadata.filter { it.ownerPlayerNumber == 2 }
    private var nextDecisionMs = 1_500L
    private var turn = 0

    fun choose(elapsedMs: Long, packet: JSONObject): JSONObject? {
        if (elapsedMs < nextDecisionMs) return null
        val state = packet.getJSONObject("local").getJSONObject("state")
        if (state.optString("phase") != "IN_MATCH") return null
        nextDecisionMs = elapsedMs + 4_000L
        val guest = packet.getJSONObject("guest")
        val coins = guest.getJSONObject("economy").getInt("coins")
        val towers = state.getJSONArray("towers")
        val occupied = (0 until towers.length()).map { towers.getJSONObject(it).getString("slotId") }.toSet()
        val freeSlot = ownedSlots.firstOrNull { it.id !in occupied }
        val tower = towerCards[ownedSlots.count { it.id in occupied } % towerCards.size]
        val index = turn
        val command = JSONObject().put("actionId", "training-$index")
        if (freeSlot != null && index % 3 == 1 && coins >= balance.towerCost(tower)) {
            turn++
            return command.put("kind", "build").put("card", tower.wireId).put("slotId", freeSlot.id)
        }
        val preferred = troopCards[index % troopCards.size]
        val troop = preferred.takeIf { coins >= balance.troopCost(it) }
            ?: troopCards.firstOrNull { coins >= balance.troopCost(it) }
            ?: return null
        turn++
        return command.put("kind", "deploy").put("card", troop.wireId)
            .put("position", map.pathTotalLength.toDouble() * if (index % 4 == 0) 0.58 else 0.68)
    }
}
