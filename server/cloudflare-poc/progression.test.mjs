import assert from "node:assert/strict";
import test from "node:test";
import { applyProgression, progressionView, readCardProgress } from "./src/progression.mjs";
import { cloneMatchBalance, levelStat, normalizeCardLevels } from "./src/match-balance.mjs";
import { advanceCombat, deployTroops, initializeCombatState } from "./src/match-engine.mjs";
import { createSharedMap } from "./src/shared-map.mjs";

test("daily coin gifts increase, reset after a gap, and wrap after seven claims", () => {
  let date = null, streak = 0, coins = 0;
  for (let day = 1; day <= 7; day++) {
    const now = Date.UTC(2026, 11, day);
    const pending = progressionView(coins, {}, date, streak, now);
    assert.equal(pending.daily.day, day);
    const claim = applyProgression(pending, "daily");
    ({ lastClaim: date, streak, coins } = claim);
    assert.equal(claim.earned, 100 + 50 * (day - 1));
    const again = progressionView(coins, {}, date, streak, now);
    assert.deepEqual(applyProgression(again, "daily"), { error: "DAILY_ALREADY_CLAIMED" });
  }
  assert.equal(coins, 1750);
  assert.equal(progressionView(coins, {}, date, 7, Date.UTC(2026, 11, 8)).daily.day, 1);
  assert.equal(progressionView(coins, {}, date, 3, Date.UTC(2026, 11, 9)).daily.day, 1);
});

test("a 150-coin chest grants exactly five copies and counts repeat draws", () => {
  const view = progressionView(150, {}, null, 0);
  const result = applyProgression(view, "chest", null, () => 0);
  assert.equal(result.coins, 0);
  assert.equal(result.loot.length, 5);
  assert.deepEqual(result.cards[result.loot[0]], { level: 1, copies: 5 });
  assert.deepEqual(view.cards, {});
  assert.deepEqual(applyProgression({ ...view, coins: 149 }, "chest"), { error: "CHEST_NOT_ENOUGH_COINS" });
});

test("upgrading spends the cost for the current level and stops at level five", () => {
  for (const [level, cost] of [[1, 5], [2, 10], [3, 15], [4, 20]]) {
    const view = copies => progressionView(200, { ariete: { level, copies } }, null, 0);
    assert.equal(applyProgression(view(cost - 1), "upgrade", "ariete").error, "CARD_NOT_ENOUGH_COPIES");
    const result = applyProgression(view(cost + 2), "upgrade", "ariete");
    assert.equal(result.upgradeCost, cost);
    assert.deepEqual(result.cards.ariete, { level: level + 1, copies: 2 });
  }
  const view = progressionView(200, {
    ariete: { level: 1, copies: 24 },
    arrow_tower: { level: 5, copies: 40 },
    espadachin: { level: 4, copies: 19 }
  }, null, 0);
  const next = applyProgression(view, "upgrade", "ariete");
  assert.deepEqual(next.cards.ariete, { level: 2, copies: 19 });
  assert.equal(next.coins, 200);
  assert.equal(applyProgression(view, "upgrade", "arrow_tower").error, "CARD_MAX_LEVEL");
  assert.equal(applyProgression(view, "upgrade", "espadachin").error, "CARD_NOT_ENOUGH_COPIES");
  assert.equal(applyProgression(view, "upgrade", "__proto__").error, "UNKNOWN_CARD");
  assert.deepEqual(readCardProgress('{"ariete":{"level":2,"copies":4},"exploradores":{"level":8,"copies":5}}'),
    { ariete: { level: 2, copies: 4 } });
  assert.deepEqual(normalizeCardLevels({ ariete: 2, exploradores: 99, escudero: 2.5, arrow_tower: "3" },
    ["ariete", "exploradores", "escudero", "arrow_tower"]), { ariete: 2 });
});

test("the shared combat engine gives the same troop different stats per player at the same cost", () => {
  const match = initializeCombatState({
    matchId: "progression", map: createSharedMap("levels"), balance: cloneMatchBalance(),
    players: [{ playerNumber: 1, cardLevels: { espadachin: 2 } }, { playerNumber: 2 }]
  }, 0);
  const total = match.map.path.totalLength;
  assert.ok(deployTroops(match, 1, "espadachin", total * .25, "one", 0).ok);
  assert.ok(deployTroops(match, 2, "espadachin", total * .75, "two", 0).ok);
  for (const troop of match.troops) {
    const improved = troop.ownerPlayerNumber === 1;
    assert.equal(troop.maxHealth, improved ? 66 : 60);
    assert.equal(troop.attackDamage, improved ? 11 : 10);
  }
  assert.deepEqual(match.players.map(player => player.coinsSpent), [45, 45]);
  assert.equal(levelStat(34, 2), 37);
});

test("upgraded towers do more projectile damage without changing the other side's cards", () => {
  const match = initializeCombatState({
    matchId: "tower-level", map: createSharedMap("tower-level"), balance: cloneMatchBalance(),
    players: [{ playerNumber: 1, cardLevels: { arrow_tower: 5 } }, { playerNumber: 2 }]
  }, 0);
  const slot = match.map.slots.find(candidate => candidate.owner === "player1" && candidate.coverage.length);
  const [begin, end] = slot.coverage[0];
  match.towers = [{ slotId: slot.id, ownerPlayerNumber: 1, card: "arrow_tower", cost: 100, nextShotAtElapsedMs: 100 }];
  match.troops = [{
    id: "target", ownerPlayerNumber: 2, card: "espadachin", position: (begin + end) / 2,
    health: 60, maxHealth: 60, attackDamage: 10, attackIntervalMs: 1000, pathTravelMs: 25000, nextAttackAtElapsedMs: 60_000
  }];
  advanceCombat(match, 650);
  assert.equal(match.troops[0].health, 48);
  assert.equal(match.balance.cards.towers.arrow_tower.damage, 8);
});
