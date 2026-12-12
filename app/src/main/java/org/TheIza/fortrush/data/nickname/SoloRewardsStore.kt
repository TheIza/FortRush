package org.TheIza.fortrush.data.nickname

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Completed engine recordings survive process death until the server confirms the reward. */
internal class SoloRewardsStore(context: Context, private val uid: String) {
    private val prefs = context.getSharedPreferences("fort_rush_solo_rewards", Context.MODE_PRIVATE)
    @Synchronized fun pending(): List<JSONObject> {
        val entries = JSONArray(prefs.getString(uid, "[]"))
        return List(entries.length()) { entries.getJSONObject(it) }
    }
    @Synchronized fun save(proof: JSONObject) {
        val entries = pending()
        if (entries.any { it.getString("matchId") == proof.getString("matchId") }) return
        check(prefs.edit().putString(uid, JSONArray(entries + proof).toString()).commit())
    }
    @Synchronized fun acknowledge(id: String) {
        check(prefs.edit().putString(uid, JSONArray(pending().filter { it.getString("matchId") != id }).toString()).commit())
    }
}
