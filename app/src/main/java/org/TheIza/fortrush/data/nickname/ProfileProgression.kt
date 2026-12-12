package org.TheIza.fortrush.data.nickname

import org.TheIza.fortrush.data.matchmaking.MatchTowerCard
import org.TheIza.fortrush.data.matchmaking.MatchTroopCard
import org.json.JSONObject

data class CardProgress(val copies: Int = 0, val level: Int = 1)

data class DailyGift(val date: String, val day: Int, val available: Boolean, val rewards: List<Int>)

internal val defaultUpgradeCosts = listOf(5, 10, 15, 20)

data class ProfileProgression(
    val coins: Int,
    val cards: Map<String, CardProgress>,
    val chestCost: Int,
    val chestSize: Int,
    val upgradeCosts: List<Int>,
    val daily: DailyGift
)

data class ProgressionReceipt(val progression: ProfileProgression, val loot: List<String>, val earned: Int)

private val cardIds = (MatchTroopCard.entries.map { it.wireId } + MatchTowerCard.entries.map { it.wireId }).toSet()

internal fun JSONObject.cardProgress(): Map<String, CardProgress> = cardIds.mapNotNull { id ->
    val data = optJSONObject(id) ?: return@mapNotNull null
    val level = data.optInt("level", 1)
    val copies = data.optInt("copies", -1)
    if (level in 1..5 && copies >= 0) id to CardProgress(copies, level) else null
}.toMap()

internal fun JSONObject.profileProgression(): ProfileProgression? {
    val daily = optJSONObject("daily") ?: return null
    val rewards = daily.optJSONArray("rewards") ?: return null
    val values = List(rewards.length()) { rewards.optInt(it) }
    val day = daily.optInt("day")
    val date = daily.optString("date")
    val coins = optInt("coins", -1)
    val cost = optInt("chestCost")
    val size = optInt("chestSize")
    val maxLevel = optInt("maxLevel")
    val upgradeCosts = optJSONArray("upgradeCosts")?.let { costs ->
        List(costs.length()) { costs.optInt(it) }
    } ?: List((maxLevel - 1).coerceIn(0, 4)) { optInt("upgradeCopies") }
    if (values.size != 7 || values.any { it <= 0 } || day !in 1..7 || date.isBlank() ||
        coins < 0 || cost <= 0 || size <= 0 || maxLevel !in 1..5 ||
        upgradeCosts.size != maxLevel - 1 || upgradeCosts.any { it <= 0 }
    ) return null
    return ProfileProgression(coins, optJSONObject("cards")?.cardProgress().orEmpty(), cost, size, upgradeCosts,
        DailyGift(date, day, daily.optBoolean("available"), values))
}
