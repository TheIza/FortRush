package org.TheIza.fortrush.prototype

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EngineParityTest {
    @Test fun originalWorkerModulesMatchNodeReference() {
        val (actual, expected) = QuickJsParityRunner.run(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals("Android QuickJS result must exactly match the Node reference", expected, actual)
    }
}
