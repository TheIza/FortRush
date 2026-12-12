import assert from "node:assert/strict";
import test from "node:test";
import { readFile } from "node:fs/promises";
import { SourceTextModule } from "node:vm";

const modules = new Map();
const files = ["match-engine.mjs", "match-balance.mjs", "shared-map.mjs", "map-v2.mjs", "lan-engine.mjs"];
for (const file of files) {
  const resource = file === "lan-engine.mjs" ? "../src/main/assets/lan/" : "../../server/cloudflare-poc/src/";
  modules.set(file, new SourceTextModule(await readFile(new URL(resource + file, import.meta.url), "utf8"), { identifier: file }));
}
const module = modules.get("lan-engine.mjs");
await module.link(name => modules.get(name.split("/").pop()));
await module.evaluate();
const { createLanEngine } = module.namespace;

function match() {
  const send = createLanEngine("test-match", "test-seed");
  const setup = send({ op: "prepare" });
  send({ op: "start" });
  return {
    setup, send,
    tick: (time, full = false) => send({ op: "state", time, full }),
    action: (playerNumber, time, action) => send({ op: "action", playerNumber, time, action })
  };
}

test("Both players get the original map, their own coins and authoritative placement results", () => {
  const { setup, tick, action } = match();
  assert.deepEqual(match().setup, setup);
  assert.ok([8, 10].includes(setup.map.slots.length));
  const p1 = setup.map.slots.find(slot => slot.owner === "player1");
  const p2 = setup.map.slots.find(slot => slot.owner === "player2");
  const build = { kind: "build", card: "arrow_tower", slotId: p1.id, actionId: "build" };
  assert.equal(action(2, 0, build).reason, "NOT_YOUR_SLOT");
  assert.equal(action(1, 0, build).ok, true);
  assert.equal(action(1, 0, { ...build, slotId: p2.id }).ok, true);
  const afterBuild = tick(0, true);
  assert.equal(afterBuild.local.state.towers.length, 1);
  assert.equal(afterBuild.local.economy.coins, 50);
  assert.equal(afterBuild.guest.economy.coins, 150);
  assert.equal(action(1, 0, { kind: "sell", slotId: p1.id, actionId: "sell" }).refund, 50);
  assert.equal(tick(0).local.economy.coins, 100);
  assert.equal(action(2, 0, { kind: "deploy", card: "escudero", position: setup.map.path.totalLength * 0.8, actionId: "p2" }).ok, true);
  const state = tick(100);
  assert.equal(state.local.state.troops.length, 2);
  assert.equal(state.guest.changes.troops.upsert.length, 2);
  assert.equal(state.guest.baseSequence + 1, state.guest.changes.sequence);
  assert.equal(action(1, 100, { kind: "surrender", actionId: "end" }).ok, true);
  const ended = tick(101);
  assert.equal(ended.local.state.result.reason, "SURRENDER");
  assert.equal(ended.guest.state.result.winnerPlayerNumber, 2);
});

test("Periodic full state, explicit resynchronization and timed finish", () => {
  const { tick } = match();
  assert.equal(tick(0).guest.state.sequence, 1);
  for (let i = 2; i < 10; i++) assert.equal(tick(i * 100).guest.changes.sequence, i);
  assert.equal(tick(1000).guest.state.sequence, 10);
  assert.equal(tick(1000, true).local.state.remainingMs, 239000);
  assert.equal(tick(240000).local.state.phase, "SUDDEN_DEATH");
  const finished = tick(246000);
  assert.equal(finished.local.state.phase, "FINISHED");
  assert.equal(finished.guest.state.result.reason, "SUDDEN_DEATH_DRAW");
});

test("LAN and bot can use different per-player levels without changing the deck cost", () => {
  const send = createLanEngine("test-levels", "test-seed", undefined, undefined, { espadachin: 3 }, { espadachin: 2 });
  const setup = send({ op: "prepare" });
  send({ op: "start" });
  const length = setup.map.path.totalLength;
  for (const number of [1, 2]) {
    const position = length * (number === 1 ? 0.3 : 0.7);
    const action = { kind: "deploy", actionId: "play", card: "espadachin", position };
    assert.equal(send({ op: "action", playerNumber: number, time: 0, action }).ok, true);
  }
  const { local, guest } = send({ op: "state", full: true, time: 0 });
  for (const troop of local.state.troops) assert.equal(troop.maxHealth, troop.ownerPlayerNumber === 1 ? 72 : 66);
  assert.equal(local.economy.coins, 105);
  assert.equal(guest.economy.coins, 105);
});
test("Troops can destroy the opponent's castle before the timer", () => {
  const { setup, tick, action } = match();
  const deployPosition = setup.map.path.totalLength * 0.45;
  let current;
  for (let time = 0; time < 240000; time += 500) {
    if (time % 9000 === 0) action(1, time, { kind: "deploy", card: "espadachin", position: deployPosition, actionId: "wave-" + time });
    current = tick(time);
    if (current.local.state.result) break;
  }
  assert.equal(current.local.state.player2.wallHealth, 0);
  assert.equal(current.local.state.player2.castleHealth, 0);
  assert.equal(current.local.state.result.winnerPlayerNumber, 1);
  assert.equal(current.guest.state.result.winnerPlayerNumber, 1);
  assert.ok(current.local.state.result.elapsedMatchMs < 240000);
});
test("An intact LAN wall stops troops in front of the visible gate in both directions", () => {
  const { gateStation } = module.namespace;
  for (const attacker of [1, 2]) {
    const { setup, tick, action } = match();
    const defender = attacker === 1 ? 2 : 1;
    const gate = gateStation(setup.map.path, setup.map.wallGates["player" + defender]);
    const position = setup.map.path.totalLength * (attacker === 1 ? .46 : .54);
    assert.ok(action(attacker, 0, { kind: "deploy", card: "espadachin", position, actionId: "wall" }).ok);
    let attacked = false;
    for (let time = 500; time <= 20000; time += 500) {
      const { local: { state } } = tick(time, true);
      const vitals = state["player" + defender];
      assert.equal(vitals.castleHealth, setup.balance.structures.castleHealth);
      if (vitals.wallHealth === 0) break;
      for (const troop of state.troops) {
        assert.ok(attacker === 1 ? troop.pathDistance < gate : troop.pathDistance > gate);
      }
      attacked ||= vitals.wallHealth < setup.balance.structures.wallHealth;
    }
    assert.ok(attacked);
  }
});

test("validates separate four-card decks and rejects actions outside them", () => {
  const hostDeck = ["ariete", "escudero", "frost_tower", "cannon_tower"];
  const guestDeck = ["exploradores", "espadachin", "ballista_tower", "arrow_tower"];
  assert.throws(() => createLanEngine("test-deck", "seed", ["ariete", "ariete", "frost_tower", "ballista_tower"]), /INVALID_DECK/);
  assert.throws(() => createLanEngine("test-deck", "seed", ["ariete", "escudero", "espadachin", "exploradores"]), /INVALID_DECK/);
  const run = createLanEngine("test-deck", "seed", hostDeck, guestDeck);
  const setup = run({ op: "prepare" });
  assert.deepEqual(setup.decks, [hostDeck, guestDeck]);
  const slot = setup.map.slots.find(({ owner }) => owner === "player2");
  const station = setup.map.path.totalLength;
  run({ op: "start" });
  const action = (playerNumber, kind, card, actionId, extra) =>
    run({ op: "action", playerNumber, action: { kind, card, actionId, ...extra } });
  assert.equal(action(1, "deploy", "exploradores", "no", { position: station * 0.3 }).reason, "CARD_NOT_IN_DECK");
  assert.equal(action(2, "build", "frost_tower", "no", { slotId: slot.id }).reason, "CARD_NOT_IN_DECK");
  assert.equal(run({ op: "state", full: true }).guest.economy.coins, 150);
  assert.equal(action(1, "deploy", "ariete", "ram", { position: station * 0.3 }).ok, true);
  assert.equal(action(2, "build", "ballista_tower", "ballista", { slotId: slot.id }).ok, true);
  const final = run({ op: "state", time: 100, full: true });
  assert.equal(final.local.state.troops[0].card, "ariete");
  assert.equal(final.guest.state.towers[0].card, "ballista_tower");
});
