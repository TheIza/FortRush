import { readFile } from "node:fs/promises";
import { SourceTextModule } from "node:vm";
import { performance } from "node:perf_hooks";
import assert from "node:assert/strict";

const benchmarkSource = await readFile(new URL("../src/androidTest/assets/lan-load-fixture.js", import.meta.url), "utf8");

async function load(oldDir) {
  const entries = new Map();
  for (const name of ["match-engine.mjs", "match-balance.mjs", "shared-map.mjs", "map-v2.mjs", "lan-engine.mjs"]) {
    const isLan = name === "lan-engine.mjs";
    const path = oldDir && (isLan || name === "match-engine.mjs")
      ? `${oldDir}/${name.replace(".mjs", "-anterior.mjs")}`
      : new URL((isLan ? "../src/main/assets/lan/" : "../../server/cloudflare-poc/src/") + name, import.meta.url);
    let source = await readFile(path, "utf8");
    if (isLan) source = source.replace("  return function command(", benchmarkSource + "  return function command(")
      .replace('    switch (op) {', '    if (op === "fixture") return seedRoster(action.troops, action.towers, time);\n    switch (op) {');
    entries.set(name, new SourceTextModule(source, { identifier: name }));
  }
  const root = entries.get("lan-engine.mjs");
  await root.link(name => entries.get(name.split("/").pop()));
  await root.evaluate();
  return root.namespace.createLanEngine;
}

for (const [label, path] of [["antes", process.argv[2]], ["después", undefined]]) {
  if (label === "antes" && !path) continue;
  const create = await load(path);
  for (const [troops, towers] of [[1, 0], [10, 3], [20, 5]]) {
    const command = create("benchmark", "presentacion-15");
    command({op:"start"});
    const samples = [];
    let deltaBytes = 0, fullBytes = 0, deltas = 0, fulls = 0;
    for (let i = 1; i <= 550; i++) {
      const time = i * 100;
      command({op:"fixture", time, action:{troops,towers}});
      const start = performance.now();
      const wire = command({op:"state", time});
      const snapshot = JSON.stringify(wire.guest);
      samples.push(performance.now() - start);
      if (i === 1) {
        assert.equal(wire.local.state.troops.length, 2 * troops);
        assert.equal(wire.local.state.towers.length, 2 * towers);
      }
      if (i <= 50) { samples.pop(); continue; }
      if (wire.guest.state) { fulls++; fullBytes += Buffer.byteLength(snapshot); }
      else { deltas++; deltaBytes += Buffer.byteLength(snapshot); }
    }
    samples.sort((a,b)=>a-b);
    console.log(JSON.stringify({
      label, troops:2*troops, towers:2*towers, samples:samples.length,
      meanMs:+(samples.reduce((a,b)=>a+b,0)/samples.length).toFixed(3),
      p95Ms:+samples[Math.ceil(samples.length*.95)-1].toFixed(3), maxMs:+samples.at(-1).toFixed(3),
      deltaBytes:Math.round(deltaBytes/deltas), fullBytes:Math.round(fullBytes/fulls)
    }));
  }
}
