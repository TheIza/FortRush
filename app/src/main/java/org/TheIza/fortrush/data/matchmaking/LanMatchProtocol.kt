package org.TheIza.fortrush.data.matchmaking

import java.security.MessageDigest
import java.util.UUID

internal const val LAN_MATCH_PROTOCOL_VERSION = 6

internal data class LanPlayerIdentity(
    val playerId: String,
    val accountKey: String,
    val nickname: String,
    val protocolVersion: Int,
    val appVersion: String
)

internal fun newLanPlayerId(): String = UUID.randomUUID().toString().lowercase()

internal fun lanAccountKey(firebaseUid: String): String = MessageDigest
    .getInstance("SHA-256")
    .digest(firebaseUid.toByteArray(Charsets.UTF_8))
    .joinToString("") { byte -> "%02x".format(byte) }

/** Stable UUID ordering elects the lower ID as host for every peer pair. */
internal fun lanFriendTag(first: String, second: String): String =
    lanAccountKey(listOf(first, second).sorted().joinToString(":")).take(24)

internal fun compareLanPlayerIds(first: String, second: String): Int {
    val firstUuid = UUID.fromString(first)
    val secondUuid = UUID.fromString(second)
    val most = java.lang.Long.compareUnsigned(firstUuid.mostSignificantBits, secondUuid.mostSignificantBits)
    return if (most != 0) most else java.lang.Long.compareUnsigned(firstUuid.leastSignificantBits, secondUuid.leastSignificantBits)
}

internal enum class LanReservationRejection {
    NOT_HOST, INVALID_PLAYER_ID, SELF_MATCH, INCOMPATIBLE_PROTOCOL, INCOMPATIBLE_APP,
    ALREADY_RESERVED, DUPLICATE_PLAYER
}

internal sealed interface LanReservationResult {
    data class Accepted(val matchId: String) : LanReservationResult
    data class Rejected(val reason: LanReservationRejection) : LanReservationResult
}

/** Synchronized host-side gate: one outstanding/committed reservation per device. */
internal class LanReservationBook(private val local: LanPlayerIdentity) {
    private data class Reservation(val matchId: String, val peer: LanPlayerIdentity, var committed: Boolean)
    private var reservation: Reservation? = null

    @Synchronized
    fun reserve(peer: LanPlayerIdentity): LanReservationResult {
        if (runCatching { UUID.fromString(peer.playerId) }.isFailure) {
            return LanReservationResult.Rejected(LanReservationRejection.INVALID_PLAYER_ID)
        }
        if (compareLanPlayerIds(local.playerId, peer.playerId) >= 0) {
            return LanReservationResult.Rejected(LanReservationRejection.NOT_HOST)
        }
        if (local.accountKey == peer.accountKey) {
            return LanReservationResult.Rejected(LanReservationRejection.SELF_MATCH)
        }
        if (local.protocolVersion != peer.protocolVersion) {
            return LanReservationResult.Rejected(LanReservationRejection.INCOMPATIBLE_PROTOCOL)
        }
        if (local.appVersion != peer.appVersion) {
            return LanReservationResult.Rejected(LanReservationRejection.INCOMPATIBLE_APP)
        }
        if (reservation != null) {
            val reason = if (reservation?.peer?.playerId == peer.playerId) {
                LanReservationRejection.DUPLICATE_PLAYER
            } else LanReservationRejection.ALREADY_RESERVED
            return LanReservationResult.Rejected(reason)
        }
        val matchId = UUID.randomUUID().toString()
        reservation = Reservation(matchId, peer, committed = false)
        return LanReservationResult.Accepted(matchId)
    }

    @Synchronized
    fun confirm(matchId: String): Boolean {
        val current = reservation ?: return false
        if (current.matchId != matchId || current.committed) return false
        current.committed = true
        return true
    }

    @Synchronized
    fun release(matchId: String? = null): Boolean {
        val current = reservation ?: return false
        if (matchId != null && current.matchId != matchId) return false
        reservation = null
        return true
    }

    @Synchronized
    fun isReserved(): Boolean = reservation != null
}
