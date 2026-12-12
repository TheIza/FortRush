package org.TheIza.fortrush.data.matchmaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LanMatchProtocolTest {
    private val host = identity(ID_1, "account-host")
    private val guest = identity(ID_2, "account-guest")

    @Test
    fun lowerUuidAlwaysBecomesHost() {
        assertTrue(compareLanPlayerIds(ID_1, ID_2) < 0)
        assertTrue(compareLanPlayerIds(ID_2, ID_1) > 0)
        assertEquals(0, compareLanPlayerIds(ID_1, ID_1))
    }

    @Test
    fun reservationsRejectSelfAndIncompatibleVersions() {
        val book = LanReservationBook(host)
        assertEquals(
            LanReservationResult.Rejected(LanReservationRejection.SELF_MATCH),
            book.reserve(guest.copy(accountKey = host.accountKey))
        )
        assertEquals(
            LanReservationResult.Rejected(LanReservationRejection.INCOMPATIBLE_PROTOCOL),
            book.reserve(guest.copy(protocolVersion = host.protocolVersion + 1))
        )
        assertEquals(
            LanReservationResult.Rejected(LanReservationRejection.INCOMPATIBLE_APP),
            book.reserve(guest.copy(appVersion = "different"))
        )
        assertFalse(book.isReserved())
    }

    @Test
    fun onlyHostAcceptsAndReservationRequiresBilateralConfirmation() {
        val guestSide = LanReservationBook(guest)
        assertEquals(
            LanReservationResult.Rejected(LanReservationRejection.NOT_HOST),
            guestSide.reserve(host)
        )

        val hostSide = LanReservationBook(host)
        val accepted = hostSide.reserve(guest) as LanReservationResult.Accepted
        assertTrue(hostSide.isReserved())
        assertTrue(hostSide.confirm(accepted.matchId))
        assertFalse(hostSide.confirm(accepted.matchId))
        assertFalse(hostSide.release("another-match"))
        assertTrue(hostSide.release(accepted.matchId))
        assertFalse(hostSide.isReserved())
    }

    @Test
    fun concurrentGuestsCannotReserveSameHostTwice() {
        val book = LanReservationBook(host)
        val pool = Executors.newFixedThreadPool(8)
        val ready = CountDownLatch(8)
        val start = CountDownLatch(1)
        val acceptedCount = AtomicInteger()
        val futures = (0 until 8).map { index ->
            pool.submit {
                ready.countDown()
                start.await()
                if (book.reserve(identity(uuid(index + 2), "account-$index")) is LanReservationResult.Accepted) {
                    acceptedCount.incrementAndGet()
                }
            }
        }
        assertTrue(ready.await(3, TimeUnit.SECONDS))
        start.countDown()
        futures.forEach { it.get(3, TimeUnit.SECONDS) }
        pool.shutdownNow()
        assertEquals(1, acceptedCount.get())
    }

    @Test
    fun accountFingerprintIsStableAndDoesNotContainUid() {
        val fingerprint = lanAccountKey("firebase-user-id")
        assertEquals(64, fingerprint.length)
        assertTrue(fingerprint.matches(Regex("[a-f0-9]{64}")))
        assertEquals(fingerprint, lanAccountKey("firebase-user-id"))
        assertTrue(fingerprint != lanAccountKey("another-user-id"))
    }

    private fun identity(playerId: String, account: String) = LanPlayerIdentity(
        playerId = playerId,
        accountKey = lanAccountKey(account),
        nickname = "Jugador",
        protocolVersion = LAN_MATCH_PROTOCOL_VERSION,
        appVersion = "1.0"
    )

    private fun uuid(number: Int) = "00000000-0000-0000-0000-%012d".format(number)

    private companion object {
        const val ID_1 = "00000000-0000-0000-0000-000000000001"
        const val ID_2 = "00000000-0000-0000-0000-000000000002"
    }
}
