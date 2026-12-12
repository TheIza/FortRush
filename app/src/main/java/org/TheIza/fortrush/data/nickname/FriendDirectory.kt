package org.TheIza.fortrush.data.nickname

import org.json.JSONArray
import org.json.JSONObject

data class Friend(val id: String, val nickname: String) {
    companion object {
        internal fun fromJson(json: JSONObject) = Friend(json.getString("id"), json.getString("nickname"))
    }
}

data class FriendDirectory(
    val code: String, val friends: List<Friend>,
    val requests: List<Friend> = emptyList(), val sent: List<Friend> = emptyList()
) {
    fun toJson(): String {
        fun entries(items: List<Friend>) = JSONArray(items.map { JSONObject().put("id", it.id).put("nickname", it.nickname) })
        return JSONObject().put("code", code).put("friends", entries(friends))
            .put("requests", entries(requests)).put("sent", entries(sent)).toString()
    }
    companion object {
        internal fun fromJson(json: JSONObject): FriendDirectory {
            fun entries(key: String): List<Friend> {
                val items = json.optJSONArray(key) ?: return emptyList()
                return List(items.length()) { Friend.fromJson(items.getJSONObject(it)) }
            }
            return FriendDirectory(json.getString("code"), entries("friends"), entries("requests"), entries("sent"))
        }
    }
}
