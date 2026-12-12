package org.TheIza.fortrush

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.TheIza.fortrush.ui.components.GameImages
import org.TheIza.fortrush.data.nickname.SoloRewardsStore
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FinalDeliveryTest {
    @Test fun changingTabsReusesTheOriginalBitmapWithoutDecodingItAgain() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = R.drawable.fr_fondo_inicio
        val baselineStart = SystemClock.elapsedRealtimeNanos()
        repeat(5) { BitmapFactory.decodeResource(context.resources, id).recycle() }
        val baselineMs = (SystemClock.elapsedRealtimeNanos() - baselineStart) / 1e6
        val image = GameImages.load(context, id)
        val cachedStart = SystemClock.elapsedRealtimeNanos()
        repeat(100) { assertSame(image, GameImages.load(context, id)) }
        val cachedMs = (SystemClock.elapsedRealtimeNanos() - cachedStart) / 1e6
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, id, bounds)
        assertEquals(bounds.outWidth, image.width)
        assertEquals(bounds.outHeight, image.height)
        Log.i("FortRushQA", "bitmap original5ReadsMs=$baselineMs cached100ReadsMs=$cachedMs originalSize=${image.width}x${image.height}")
        Unit
    }

    @Test fun pendingSoloResultsSurviveRestartAndDoNotDuplicate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uid = "solo-qa-" + System.nanoTime()
        val store = SoloRewardsStore(context, uid)
        val proof = JSONObject().put("matchId", "same-result").put("commands", org.json.JSONArray())
        store.save(proof); store.save(proof)
        val restored = SoloRewardsStore(context, uid)
        assertEquals(1, restored.pending().size)
        restored.acknowledge("same-result")
        assertTrue(SoloRewardsStore(context, uid).pending().isEmpty())
    }
}
