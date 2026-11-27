package org.TheIza.fortrush.prototype

import android.content.Context
import com.dokar.quickjs.ModuleContent
import com.dokar.quickjs.binding.function
import com.dokar.quickjs.moduleLoader
import com.dokar.quickjs.quickJs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

internal object QuickJsParityRunner {
    fun run(context: Context): Pair<String, String> = runBlocking(Dispatchers.Default) {
        val sources = listOf("match-engine.mjs", "match-balance.mjs", "parity-entry.mjs").associateWith { name ->
            val path = if (name.startsWith("match-")) name else name
            val asset = if (name.startsWith("match-")) "engine/$path" else path
            context.assets.open(asset).bufferedReader().use { it.readText() }
        }
        val fixtures = context.assets.open("parity-case.json").bufferedReader().use { it.readText() }
        val expected = context.assets.open("parity-expected.json").bufferedReader().use { it.readText().trim() }
        var emitted: String? = null
        val loader = moduleLoader {
            normalize { _, requested -> requested.substringAfterLast('/') }
            load { name -> sources[name]?.let(ModuleContent::Source) }
        }
        val actual = quickJs(moduleLoader = loader) {
            evaluate<Unit>("globalThis.structuredClone = value => JSON.parse(JSON.stringify(value)); void 0;", filename = "compat.js")
            function<String, String>("readFixtures") { fixtures }
            function<String, Unit>("emitResult") { emitted = it }
            evaluate<Any?>(
                "import { runParityTrace } from './parity-entry.mjs'; const cases = JSON.parse(readFixtures('cases')); emitResult(JSON.stringify(cases.map(runParityTrace))); void 0;",
                filename = "entry.mjs",
                asModule = true
            )
            emitted ?: error("QuickJS no devolvió resultado")
        }
        actual to expected
    }
}
