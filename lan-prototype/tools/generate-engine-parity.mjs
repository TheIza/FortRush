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
  const input = JSON.parse(fs.readFileSync(path.join(assetDir, "parity-case.json"), "utf8"));
  const expected = JSON.stringify(runParityTrace(input));
  fs.writeFileSync(path.join(assetDir, "parity-expected.json"), expected + "\n");
  process.stdout.write(expected + "\n");
} finally {
  fs.rmSync(temp, { recursive: true, force: true });
}
