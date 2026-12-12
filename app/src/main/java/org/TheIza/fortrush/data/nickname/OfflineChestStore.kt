package org.TheIza.fortrush.data.nickname

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Persist the server's chest draws and unacknowledged purchases atomically per account. */
internal class OfflineChestStore(context: Context, private val uid: String) {
    private val preferences = context.getSharedPreferences("fort_rush_offline_chests", Context.MODE_PRIVATE)
    private fun read(): JSONObject = preferences.getString(uid, null)?.let(::JSONObject) ?: JSONObject()
    private fun save(state: JSONObject) {
        check(preferences.edit().putString(uid, state.toString()).commit()) {
            "No se pudo guardar el cofre. Vuelve a intentarlo."
        }
    }

    @Synchronized fun current(): ProfileProgression? = projected(read())

    @Synchronized fun receive(value: ProfileProgression): ProfileProgression {
        val state = read().put("base", value.toJson())
        save(state)
        return requireNotNull(projected(state))
    }

    @Synchronized fun tickets(value: JSONArray) {
        save(read().put("tickets", value))
    }

    @Synchronized fun pending(): List<String> {
        val queue = read().optJSONArray("pending") ?: return emptyList()
        return List(queue.length()) { queue.getJSONObject(it).getString("requestId") }
    }

    @Synchronized fun open(): ProgressionReceipt {
        val state = read()
        val view = requireNotNull(projected(state)) { "Carga tu perfil una vez para abrir cofres sin conexión." }
        check(view.coins >= view.chestCost) { "No tienes monedas suficientes para abrir el cofre." }
        val queue = state.optJSONArray("pending") ?: JSONArray()
        val used = List(queue.length()) { queue.getJSONObject(it).getString("requestId") }.toSet()
        val offers = state.optJSONArray("tickets") ?: JSONArray()
        val ticket = (0 until offers.length()).map { offers.getJSONObject(it) }
            .firstOrNull { it.getString("requestId") !in used }
            ?: error("Conéctate una vez para preparar más cofres sin conexión.")
        queue.put(ticket)
        state.put("pending", queue)
        save(state)
        val loot = ticket.getJSONArray("loot")
        return ProgressionReceipt(requireNotNull(projected(state)), List(loot.length()) { loot.getString(it) }, 0)
    }

    @Synchronized fun acknowledge(id: String, value: ProfileProgression): ProfileProgression {
        val state = read()
        val queue = state.optJSONArray("pending") ?: JSONArray()
        if ((0 until queue.length()).none { queue.getJSONObject(it).getString("requestId") == id }) {
            return requireNotNull(projected(state))
        }
        state.put("pending", JSONArray((0 until queue.length()).map { queue.getJSONObject(it) }
            .filter { it.getString("requestId") != id }))
        val offers = state.optJSONArray("tickets") ?: JSONArray()
        state.put("tickets", JSONArray((0 until offers.length()).map { offers.getJSONObject(it) }
            .filter { it.getString("requestId") != id }))
        state.put("base", value.toJson())
        save(state)
        return requireNotNull(projected(state))
    }

    private fun projected(state: JSONObject): ProfileProgression? {
        var view = state.optJSONObject("base")?.profileProgression() ?: return null
        val queue = state.optJSONArray("pending") ?: return view
        for (index in 0 until queue.length()) {
            val loot = queue.getJSONObject(index).getJSONArray("loot")
            val cards = view.cards.toMutableMap()
            for (draw in 0 until loot.length()) {
                val id = loot.getString(draw)
                val old = cards[id] ?: CardProgress()
                cards[id] = old.copy(copies = old.copies + 1)
            }
            view = view.copy(coins = (view.coins - view.chestCost).coerceAtLeast(0), cards = cards)
        }
        return view
    }
}

internal fun ProfileProgression.toJson(): JSONObject = JSONObject()
    .put("coins", coins).put("chestCost", chestCost).put("chestSize", chestSize).put("maxLevel", 5)
    .put("upgradeCosts", JSONArray(upgradeCosts))
    .put("cards", JSONObject().also { json ->
        cards.forEach { (id, value) ->
            json.put(id, JSONObject().put("copies", value.copies).put("level", value.level))
        }
    })
    .put("daily", JSONObject().put("date", daily.date).put("day", daily.day)
        .put("available", daily.available).put("rewards", JSONArray(daily.rewards)))

internal fun progressionErrorMessage(error: Exception): String =
    if (error is NicknameApiException) error.message ?: "No se pudo completar la operación."
    else "No hay conexión. Tus cofres guardados siguen disponibles."
