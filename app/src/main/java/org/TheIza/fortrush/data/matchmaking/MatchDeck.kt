package org.TheIza.fortrush.data.matchmaking

import android.content.Context
import org.json.JSONArray

internal val defaultMatchDeck = listOf("espadachin", "escudero", "arrow_tower", "cannon_tower")
internal val trainingMatchDeck = listOf("exploradores", "ariete", "frost_tower", "ballista_tower")

internal fun isValidMatchDeck(deck: List<String>): Boolean {
    val troops = MatchTroopCard.entries.map { it.wireId }
    val towers = MatchTowerCard.entries.map { it.wireId }
    return deck.size == 4 && deck.toSet().size == 4 &&
        deck.all { it in troops || it in towers } && deck.any { it in troops } && deck.any { it in towers }
}

internal class LocalDeckStore(context: Context) {
    private val preferences = context.getSharedPreferences("fort_rush_decks", Context.MODE_PRIVATE)

    fun load(accountId: String): List<String> =
        preferences.getString(accountId, null)?.split(",").orEmpty()
            .takeIf(::isValidMatchDeck) ?: defaultMatchDeck

    fun save(accountId: String, deck: List<String>) {
        require(isValidMatchDeck(deck))
        preferences.edit().putString(accountId, deck.joinToString(",")).apply()
    }
}

internal fun JSONArray.matchDeck(): List<String>? =
    if (length() != 4) null else List(length()) { optString(it) }.takeIf(::isValidMatchDeck)
