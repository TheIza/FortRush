package org.TheIza.fortrush.data.nickname

import org.json.JSONArray
import org.json.JSONObject

data class Friend(val id: String, val nickname: String) {
    companion object {
        internal fun fromJson(json: JSONObject) = Friend(json.getString("id"), json.getString("nickname"))
    }
}

data class FriendDirectory(val code: String, val friends: List<Friend>) {
    fun toJson(): String = JSONObject().put("code", code).put(
        "friends", JSONArray(friends.map { JSONObject().put("id", it.id).put("nickname", it.nickname) })
    ).toString()

    companion object {
        internal fun fromJson(json: JSONObject): FriendDirectory {
            val entries = json.getJSONArray("friends")
            return FriendDirectory(json.getString("code"), List(entries.length()) {
                Friend.fromJson(entries.getJSONObject(it))
            })
        }
    }
}
