package org.TheIza.fortrush.ui.Screen

import org.junit.Assert.*
import org.junit.Test

class CardCooldownTest {
    @Test fun freshlyArrivedSnapshotsNeverBlockAReadyCard() {
        for (lag in 0L..100L) assertEquals(0L, remainingCardCooldown(0, 1000, 1000 - lag))
    }
    @Test fun serverCooldownAndTapClockAgreeAtTheirBoundary() {
        for (elapsed in 0L..3001L) {
            assertEquals((3000L - elapsed).coerceAtLeast(0L), remainingCardCooldown(3000, 1000, 1000 + elapsed))
        }
    }
}
