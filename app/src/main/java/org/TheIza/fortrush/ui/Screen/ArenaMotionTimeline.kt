package org.TheIza.fortrush.ui.Screen

import org.TheIza.fortrush.data.matchmaking.MatchGameSnapshot

internal class ArenaMotionTimeline {
    class Sample(val snapshot: MatchGameSnapshot, val receivedAtMs: Long) {
        val troopsById = snapshot.troops.associateBy { it.id }
        val projectilesById = snapshot.projectiles.associateBy { it.id }
    }
    class Frame(val before: Sample, val after: Sample, val latest: Sample, val fraction: Float, val elapsedMs: Long)

    private val samples = ArrayDeque<Sample>(6)
    private var presentedTime = Long.MIN_VALUE
    private var wasPaused = false
    private var snapshotIntervalMs = 100.0

    fun push(snapshot: MatchGameSnapshot?, receivedAtMs: Long, paused: Boolean) {
        if (snapshot == null) return
        val last = samples.lastOrNull()?.snapshot
        if (paused != wasPaused || (last != null && (last.phase != snapshot.phase ||
                snapshot.elapsedMatchMs - last.elapsedMatchMs > 5_000L))) {
            samples.clear()
            snapshotIntervalMs = 100.0
            presentedTime = Long.MIN_VALUE
        }
        if (samples.isNotEmpty() && last != null && snapshot.elapsedMatchMs > last.elapsedMatchMs) {
            val gap = (snapshot.elapsedMatchMs - last.elapsedMatchMs).coerceIn(40L, 2_000L).toDouble()
            snapshotIntervalMs = maxOf(gap, snapshotIntervalMs * .8 + gap * .2)
        }
        wasPaused = paused
        if (samples.lastOrNull()?.snapshot === snapshot) return
        if (samples.lastOrNull()?.snapshot?.elapsedMatchMs == snapshot.elapsedMatchMs) samples.removeLast()
        if (samples.size == 6) samples.removeFirst()
        samples.addLast(Sample(snapshot, receivedAtMs))
    }

    fun frame(now: Long): Frame? {
        val latest = samples.lastOrNull() ?: return null
        val newestTime = latest.snapshot.elapsedMatchMs
        val oldestTime = samples.first().snapshot.elapsedMatchMs
        // Interpolate received states only. Online alarms can arrive ~1 s apart;
        // the old 450 ms reset discarded every pair and made all movement jump.
        val delayMs = (snapshotIntervalMs * 1.1).toLong().coerceIn(145L, 1_500L)
        val target = (newestTime + (now - latest.receivedAtMs).coerceIn(0L, 2_000L) - delayMs)
            .coerceIn(oldestTime, newestTime)
        presentedTime = maxOf(target, presentedTime.coerceAtMost(newestTime))
        val afterIndex = samples.indexOfFirst { it.snapshot.elapsedMatchMs >= presentedTime }
            .let { if (it < 0) samples.lastIndex else it }
        val after = samples[afterIndex]
        val before = samples[(afterIndex - 1).coerceAtLeast(0)]
        val start = before.snapshot.elapsedMatchMs
        val span = after.snapshot.elapsedMatchMs - start
        return Frame(before, after, latest, if (span > 0) (presentedTime - start).toFloat() / span else 1f, presentedTime)
    }
}
