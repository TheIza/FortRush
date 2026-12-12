package org.TheIza.fortrush

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dokar.quickjs.ModuleContent
import com.dokar.quickjs.moduleLoader
import com.dokar.quickjs.quickJs
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanQuickJsLoadTest {
    @Test
    fun measuresQuickJsWithCurrentRosterLimits() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val fixture = instrumentation.context.assets.open("lan-load-fixture.js").bufferedReader().use { it.readText() }
        val names = listOf("match-engine.mjs", "match-balance.mjs", "shared-map.mjs", "map-v2.mjs", "lan-engine.mjs")
        val assets = names.associateWith { name -> target.assets.open("lan/$name").bufferedReader().use { it.readText() } }
        val loader = moduleLoader {
            normalize { _, requested -> requested.substringAfterLast('/') }
            load { name ->
                val source = assets[name] ?: return@load null
                ModuleContent.Source(if (name != "lan-engine.mjs") source else source
                    .replace("  return function command(", fixture + "  return function command(")
                    .replace("    switch (op) {", """    if (op === "fixture") return seedRoster(action.troops, action.towers, time);
    switch (op) {"""))
            }
        }
        quickJs(moduleLoader = loader) {
            evaluate<Unit>("globalThis.structuredClone = value => JSON.parse(JSON.stringify(value)); void 0;")
            evaluate<Any?>(
                "import { createLanEngine } from './lan-engine.mjs'; globalThis.create = createLanEngine; void 0;",
                filename = "bench-main.mjs", asModule = true
            )
            for ((troops, towers) in listOf(1 to 0, 10 to 3, 20 to 5)) {
                evaluate<Unit>("globalThis.game = create('bench','presentacion-15'); game({op:'start'}); void 0;")
                val ticks = ArrayList<Double>(200)
                var fullBytes = 0L
                var deltaBytes = 0L
                var fulls = 0
                var deltas = 0
                for (index in 1..220) {
                    val time = index * 100
                    evaluate<Unit>("game({op:'fixture',time:$time,action:{troops:$troops,towers:$towers}}); void 0;")
                    val begin = System.nanoTime()
                    val packet = JSONObject(evaluate<String>("JSON.stringify(game({op:'state',time:$time}))"))
                    val guest = packet.getJSONObject("guest")
                    val bytes = guest.toString().toByteArray(Charsets.UTF_8).size
                    val ms = (System.nanoTime() - begin) / 1_000_000.0
                    if (index == 1) {
                        val state = packet.getJSONObject("local").getJSONObject("state")
                        assertEquals(2 * troops, state.getJSONArray("troops").length())
                        assertEquals(2 * towers, state.getJSONArray("towers").length())
                    }
                    if (index <= 20) continue
                    ticks.add(ms)
                    if (guest.has("state")) { fulls++; fullBytes += bytes } else { deltas++; deltaBytes += bytes }
                }
                ticks.sort()
                Log.i("FortRushLAN", "load troops=${2 * troops} towers=${2 * towers} samples=${ticks.size} " +
                    "meanMs=${ticks.average()} p95Ms=${ticks[189]} maxMs=${ticks.last()} deltaBytes=${deltaBytes / deltas} fullBytes=${fullBytes / fulls}")
            }
        }
    }
}
