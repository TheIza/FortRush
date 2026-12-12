package org.TheIza.fortrush.data.matchmaking

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Keeps only definitive local results, never balances or Firebase credentials. */
internal class LanResultStore(context: Context) {
    private val directory = File(context.noBackupFilesDir, "lan-results")

    fun save(matchId: String, state: JSONObject, guestPacket: JSONObject? = null, token: String? = null) {
        if (state.optJSONObject("result") == null) return
        val file = file(matchId) ?: return
        directory.mkdirs()
        val record = JSONObject().put("state", state).put("guestPacket", guestPacket).put("token", token)
        write(file, record)
    }

    private fun write(file: AtomicFile, record: JSONObject) {
        val output = file.startWrite()
        try {
            output.write(record.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    fun resultForGuest(matchId: String, token: String): JSONObject? {
        if (token.isBlank()) return null
        val record = file(matchId)?.let { runCatching { JSONObject(it.readFully().toString(Charsets.UTF_8)) }.getOrNull() }
        return record?.takeIf { it.optString("token") == token }?.optJSONObject("guestPacket")
    }

    data class Ticket(val matchId: String, val token: String)

    fun rememberGuest(matchId: String, token: String, address: String, port: Int) {
        val canonical = runCatching { UUID.fromString(matchId).toString() }.getOrNull()
        if (canonical != matchId) return
        val ticket = JSONObject().put("token", token).put("address", address).put("port", port)
        val parent = File(directory, "pending").apply { mkdirs() }
        write(AtomicFile(File(parent, "$matchId.json")), ticket)
    }

    fun guestTickets(address: String, port: Int): List<Ticket> =
        File(directory, "pending").listFiles()
            ?.filter { it.extension == "json" }
            ?.mapNotNull { file ->
                runCatching {
                    val ticket = JSONObject(AtomicFile(file).readFully().toString(Charsets.UTF_8))
                    if (ticket.optString("address") == address && ticket.optInt("port") == port) {
                        Ticket(file.nameWithoutExtension, ticket.getString("token"))
                    } else null
                }.getOrNull()
            }.orEmpty()

    fun forgetGuest(matchId: String) {
        val canonical = runCatching { UUID.fromString(matchId).toString() }.getOrNull()
        if (canonical == matchId) AtomicFile(File(directory, "pending/$matchId.json")).delete()
    }

    private fun file(id: String): AtomicFile? {
        val canonical = runCatching { UUID.fromString(id).toString() }.getOrNull()
        return if (canonical == id) AtomicFile(File(directory, "$id.json")) else null
    }
}
