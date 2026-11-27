import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { pathToFileURL, fileURLToPath } from "node:url";

const project = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const source = path.join(project, "server/cloudflare-poc/src");
const assetDir = path.join(project, "lan-prototype/src/main/assets");
const temp = fs.mkdtempSync(path.join(os.tmpdir(), "fortrush-engine-parity-"));
try {
  for (const name of ["match-engine.mjs", "match-balance.mjs"]) {
    fs.copyFileSync(path.join(source, name), path.join(temp, name));
  }
  fs.copyFileSync(path.join(assetDir, "parity-entry.mjs"), path.join(temp, "parity-entry.mjs"));
  const { runParityTrace } = await import(pathToFileURL(path.join(temp, "parity-entry.mjs")));
  const inputs = JSON.parse(fs.readFileSync(path.join(assetDir, "parity-case.json"), "utf8"));
  if (!Array.isArray(inputs) || inputs.length < 2) throw new Error("Expected a matrix with multiple parity cases");
  const outputs = inputs.map((input) => {
    const first = JSON.stringify(runParityTrace(input));
    const second = JSON.stringify(runParityTrace(input));
    if (first !== second) throw new Error(`Non-deterministic Node output for ${input.id}`);
    return JSON.parse(first);
  });
  const expected = JSON.stringify(outputs);
  fs.writeFileSync(path.join(assetDir, "parity-expected.json"), expected + "\n");
  process.stdout.write(JSON.stringify({
    deterministic: true,
    scenarios: inputs.map((input) => input.id)
  }) + "\n");
} finally {
  fs.rmSync(temp, { recursive: true, force: true });
}
