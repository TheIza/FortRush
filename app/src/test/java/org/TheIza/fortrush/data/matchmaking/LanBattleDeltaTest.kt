package org.TheIza.fortrush.data.matchmaking

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanBattleDeltaTest {
    @Test
    fun deltaRequiresItsExactPredecessorAndAppliesEntityChanges() {
        val initial = JSONObject("""{"sequence":4,"phase":"IN_MATCH","troops":[{"id":"one"},{"id":"two","health":8,"card":"escudero"}],"towers":[],"projectiles":[]}""")
        val delta = JSONObject("""{"baseSequence":4,"changes":{"sequence":5,"troops":{"upsert":[{"id":"three"}],"update":[{"id":"two","health":6}],"remove":["one"]}}}""")
        val updated = requireNotNull(mergeLanDelta(initial, delta))
        assertEquals(5L, updated.getLong("sequence"))
        assertEquals("IN_MATCH", updated.getString("phase"))
        val troops = updated.getJSONArray("troops")
        assertEquals(2, troops.length())
        assertEquals("two", troops.getJSONObject(0).getString("id"))
        assertEquals(6, troops.getJSONObject(0).getInt("health"))
        assertEquals("escudero", troops.getJSONObject(0).getString("card"))
        assertEquals("three", troops.getJSONObject(1).getString("id"))
        assertEquals(4L, initial.getLong("sequence"))
        assertNull(mergeLanDelta(updated, delta))
        delta.getJSONObject("changes").put("sequence", 6)
        assertNull(mergeLanDelta(initial, delta))
    }
}
