import { createSharedMap } from "./shared-map.mjs";
import { cloneMatchBalance, accruePassiveCoins, DEFAULT_MATCH_DECK, incomeRateAtElapsedMs, isValidMatchDeck, normalizeCardLevels } from "./match-balance.mjs";
import { initializeCombatState, advanceCombat, createGameSnapshot, deployTroops, sellTower, surrenderMatch } from "./match-engine.mjs";

const entityKeys = { troops: "id", towers: "slotId", projectiles: "id" };

export { gateStation } from "./match-engine.mjs";

export function deltaBetween(previous, current) {
  const changes = { sequence: current.sequence };
  for (const [key, value] of Object.entries(current)) {
    if (key === "sequence") continue;
    const idKey = entityKeys[key];
    if (!idKey) {
      if (JSON.stringify(value) !== JSON.stringify(previous[key])) changes[key] = value;
      continue;
    }
    const before = new Map(previous[key].map(entity => [entity[idKey], entity]));
    const ids = new Set(value.map(entity => entity[idKey]));
    const upsert = [];
    const update = [];
    for (const entity of value) {
      const old = before.get(entity[idKey]);
      if (!old) {
        upsert.push(entity);
        continue;
      }
      const fields = Object.keys(entity).filter(field => entity[field] !== old[field]);
      if (fields.length) {
        const patch = { [idKey]: entity[idKey] };
        for (const field of fields) patch[field] = entity[field];
        update.push(patch);
      }
    }
    const remove = [...before.keys()].filter(id => !ids.has(id));
    if (upsert.length || update.length || remove.length) changes[key] = { upsert, update, remove };
  }
  return changes;
}

export function createLanEngine(matchId, seed, hostDeck = DEFAULT_MATCH_DECK, guestDeck = DEFAULT_MATCH_DECK, hostLevels = {}, guestLevels = {}) {
  const match = {
    matchId, map: createSharedMap(seed), balance: cloneMatchBalance(),
    players: [{ playerNumber: 1 }, { playerNumber: 2 }]
  };
  const decks = [hostDeck, guestDeck].map((deck) => {
    if (!isValidMatchDeck(deck, match.balance.cards)) throw new Error("INVALID_DECK");
    return [...deck];
  });
  match.players[0].cardLevels = normalizeCardLevels(hostLevels, decks[0]);
  match.players[1].cardLevels = normalizeCardLevels(guestLevels, decks[1]);
  const seen = [new Map(), new Map()];
  let previous;
  let lastTime = 0;

  function economy(player, time) {
    const config = match.balance.economy;
    return {
      balanceVersion: match.balance.version, startingCoins: config.startingCoins,
      maximumCoins: config.maximumCoins, incomePerSecond: incomeRateAtElapsedMs(time, config),
      startedAtServerMs: 0, serverTimeMs: time, elapsedMatchMs: time, coinsSpent: player.coinsSpent,
      coins: accruePassiveCoins(player.coinsAtLastUpdate, player.incomeAppliedThroughSecond, Math.floor(time / 1000), config)
    };
  }

  function build(player, action, time) {
    const slot = match.map.slots.find(entry => entry.id === action.slotId);
    if (!slot) return { ok: false, reason: "UNKNOWN_SLOT" };
    if (slot.owner !== "player" + player.playerNumber) return { ok: false, reason: "NOT_YOUR_SLOT" };
    if (match.towers.some(tower => tower.slotId === slot.id)) return { ok: false, reason: "SLOT_OCCUPIED" };
    const cards = match.balance.cards.towers;
    const card = Object.hasOwn(cards, action.card) ? cards[action.card] : null;
    if (!card) return { ok: false, reason: "NOT_A_TOWER_CARD" };
    if (player.lastTowerBuiltAtMs !== null && time - player.lastTowerBuiltAtMs < card.constructionCooldownMs) {
      return { ok: false, reason: "ON_COOLDOWN" };
    }
    const available = economy(player, time).coins;
    if (available < card.cost) return { ok: false, reason: "NOT_ENOUGH_COINS" };
    player.coinsAtLastUpdate = available - card.cost;
    player.incomeAppliedThroughSecond = Math.floor(time / 1000);
    player.coinsSpent += card.cost;
    player.lastTowerBuiltAtMs = time;
    match.towers.push({
      slotId: slot.id, ownerPlayerNumber: player.playerNumber, card: action.card, cost: card.cost,
      placedAtServerMs: time, nextShotAtElapsedMs: time + card.attackIntervalMs
    });
    return { ok: true };
  }

  return function command({ op, time = 0, playerNumber, action, full = false }) {
    switch (op) {
      case "prepare": return { map: match.map, balance: match.balance, decks };
      case "start": initializeCombatState(match, 0); break;
      case "state": {
        lastTime = Math.max(lastTime, time);
        advanceCombat(match, lastTime);
        const effectiveTime = match.game.result?.elapsedMatchMs ?? lastTime;
        match.game.nextSnapshotSequence++;
        const state = createGameSnapshot(match, 1, effectiveTime);
        const local = { state, economy: economy(match.players[0], effectiveTime) };
        const guest = { state: { ...state, viewerPlayerNumber: 2 }, economy: economy(match.players[1], effectiveTime) };
        const baseSequence = previous?.sequence;
        const entire = full || !previous || guest.state.sequence % 10 === 0 || !!guest.state.result;
        const wire = entire ? guest : {
          baseSequence, changes: deltaBetween(previous, guest.state), economy: guest.economy
        };
        previous = guest.state;
        return { local, guest: wire };
      }
      case "action": {
        const player = match.players[playerNumber - 1];
        if (!player || !action || typeof action.actionId !== "string" || !/^[a-zA-Z0-9-]{1,80}$/.test(action.actionId)) {
          return { ok: false, reason: "INVALID_ACTION_ID" };
        }
        const receipts = seen[playerNumber - 1];
        if (receipts.has(action.actionId)) return receipts.get(action.actionId);
        if (receipts.size >= 4096) return { ok: false, reason: "TOO_MANY_ACTIONS" };
        lastTime = Math.max(lastTime, time);
        advanceCombat(match, lastTime);
        let result;
        if (match.phase !== "IN_MATCH") result = { ok: false, reason: "INVALID_STATE" };
        else if (["build", "deploy"].includes(action.kind) && !decks[playerNumber - 1].includes(action.card)) {
          result = { ok: false, reason: "CARD_NOT_IN_DECK" };
        } else switch (action.kind) {
          case "build": result = build(player, action, lastTime); break;
          case "sell": result = sellTower(match, playerNumber, action.slotId, action.actionId, lastTime); break;
          case "deploy": result = deployTroops(match, playerNumber, action.card, action.position, action.actionId, lastTime); break;
          case "surrender": result = surrenderMatch(match, playerNumber, lastTime); break;
          default: result = { ok: false, reason: "INVALID_STATE" };
        }
        receipts.set(action.actionId, result);
        return result;
      }
      default: throw new Error("Unknown LAN command");
    }
    return {};
  };
}
