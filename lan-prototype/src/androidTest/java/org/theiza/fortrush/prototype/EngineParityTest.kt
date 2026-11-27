package org.TheIza.fortrush.prototype

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EngineParityTest {
    @Test fun originalWorkerModulesMatchNodeAcrossScenarioMatrix() {
        val (actual, expected) = QuickJsParityRunner.run(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals("Android QuickJS must match Node for every combat trace", expected, actual)
        val results = JSONArray(actual)
        val scenarioIds = (0 until results.length()).map { index ->
            results.getJSONObject(index).getString("id")
        }
        assertEquals(
            listOf(
                "mixed-troops-arrow",
                "cannon-area-and-projectiles",
                "wall-break-reward-and-gate-stop",
                "sudden-death-equal-walls-draw",
                "duplicate-invalid-actions-and-sale",
                "surrender-final-result"
            ),
            scenarioIds
        )
    }

    @Test fun repeatedQuickJsRunsProduceIdenticalJson() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = QuickJsParityRunner.run(context).first
        val second = QuickJsParityRunner.run(context).first
        assertEquals("The same fixed scenarios must produce identical Android JSON", first, second)
    }
}
