package org.TheIza.fortrush.ui.Screen

import org.TheIza.fortrush.data.matchmaking.MatchGameSnapshot
import org.TheIza.fortrush.data.matchmaking.MatchPlayerVitals
import org.junit.Assert.*
import org.junit.Test

class ArenaMotionTimelineTest {
    private fun state(time: Long) = MatchGameSnapshot(time, "IN_MATCH", time, 240_000 - time,
        MatchPlayerVitals(250f, 200f), MatchPlayerVitals(250f, 200f), emptyList(), emptyList(), emptyList(), null, 1)

    @Test fun onlineSnapshotsOneSecondApartRemainInterpolated() {
        val timeline = ArenaMotionTimeline()
        timeline.push(state(0), 0, false)
        timeline.push(state(1_000), 1_000, false)
        val frame = requireNotNull(timeline.frame(1_500))
        assertEquals(0, frame.before.snapshot.elapsedMatchMs)
        assertEquals(1_000, frame.after.snapshot.elapsedMatchMs)
        assertTrue(frame.fraction > 0f && frame.fraction < 1f)
    }

    @Test fun lanSnapshotsKeepTheShortBuffer() {
        val timeline = ArenaMotionTimeline()
        timeline.push(state(0), 0, false)
        timeline.push(state(100), 100, false)
        val frame = requireNotNull(timeline.frame(200))
        assertEquals(55, frame.elapsedMs)
    }

    @Test fun missingNetworkCannotExtrapolateTroopsBeyondTheLastState() {
        val timeline = ArenaMotionTimeline()
        timeline.push(state(0), 0, false)
        timeline.push(state(1_000), 1_000, false)
        assertEquals(1_000L, timeline.frame(30_000)?.elapsedMs)
    }

    @Test fun presentationNeverMovesBackwardsOnJitter() {
        val timeline = ArenaMotionTimeline()
        timeline.push(state(0), 0, false)
        timeline.push(state(100), 100, false)
        val first = requireNotNull(timeline.frame(220)).elapsedMs
        timeline.push(state(600), 240, false)
        assertTrue(requireNotNull(timeline.frame(250)).elapsedMs >= first)
    }
}
