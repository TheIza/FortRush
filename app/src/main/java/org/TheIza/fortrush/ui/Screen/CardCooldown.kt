package org.TheIza.fortrush.ui.Screen

/** A new snapshot can arrive after the last UI clock update; negative age is never a cooldown. */
internal fun remainingCardCooldown(remainingMs: Long, receivedAtMs: Long, nowMs: Long): Long =
    (remainingMs - (nowMs - receivedAtMs).coerceAtLeast(0L)).coerceAtLeast(0L)
