import { createLanEngine } from "./lan-engine.mjs";
import { MATCH_BALANCE, isValidMatchDeck } from "./match-balance.mjs";

export const SOLO_BOT_DECK = ["exploradores", "ariete", "frost_tower", "ballista_tower"];

/** Same decision policy as Android TrainingBot; verified against Android recordings. */
export function soloBot(setup) {
  const slots = setup.map.slots.filter(s => s.owner === "player2");
  const towers = SOLO_BOT_DECK.filter(id => setup.balance.cards.towers[id]);
  const troops = SOLO_BOT_DECK.filter(id => setup.balance.cards.troops[id]);
  let next = 1500, turn = 0;
  return (time, packet) => {
    if (time < next || packet.local.state.phase !== "IN_MATCH") return null;
    next = time + 4000;
    const coins = packet.guest.economy.coins;
    const occupied = new Set(packet.local.state.towers.map(t => t.slotId));
    const free = slots.find(s => !occupied.has(s.id));
    const tower = towers[slots.filter(s => occupied.has(s.id)).length % towers.length];
    const index = turn;
    if (free && index % 3 === 1 && coins >= setup.balance.cards.towers[tower].cost) {
      turn++;
      return { actionId: `training-${index}`, kind: "build", card: tower, slotId: free.id };
    }
    const preferred = troops[index % troops.length];
    const troop = coins >= setup.balance.cards.troops[preferred].cost ? preferred
      : troops.find(id => coins >= setup.balance.cards.troops[id].cost);
    if (!troop) return null;
    turn++;
    return { actionId: `training-${index}`, kind: "deploy", card: troop,
      position: Math.fround(setup.map.path.totalLength) * (index % 4 === 0 ? .58 : .68) };
  };
}

export function verifySoloReplay(proof, maximumLevels) {
  function require(ok) { if (!ok) throw new Error("INVALID_SOLO_REPLAY"); }
  require(proof && typeof proof.matchId === "string" && /^[a-zA-Z0-9-]{1,80}$/.test(proof.matchId));
  require(typeof proof.seed === "string" && proof.seed.length > 0 && proof.seed.length <= 80);
  require(proof.balanceVersion === MATCH_BALANCE.version && isValidMatchDeck(proof.deck));
  require(proof.levels && Object.entries(proof.levels).every(([id, level]) => proof.deck.includes(id) &&
    Number.isInteger(level) && level >= 1 && level <= (maximumLevels[id] ?? 1)));
  require(Array.isArray(proof.commands) && proof.commands.length >= 3 && proof.commands.length <= 6500);
  const engine = createLanEngine(proof.matchId, proof.seed, proof.deck, SOLO_BOT_DECK, proof.levels, {});
  const setup = engine({ op: "prepare" });
  const bot = soloBot(setup);
  let started = false, previousTime = 0, expectedBot = null, result = null;
  for (const command of proof.commands) {
    require(command && ["prepare", "start", "state", "action"].includes(command.op) && !result);
    const time = command.time ?? 0;
    require(Number.isInteger(time) && time >= previousTime && time <= 260000);
    if (expectedBot) {
      require(command.op === "action" && command.playerNumber === 2 && time === previousTime);
      for (const key of ["kind", "actionId", "card", "slotId", "position"]) {
        require(expectedBot[key] === undefined || (key === "position"
          ? Math.abs(command.action?.[key] - expectedBot[key]) < .001
          : command.action?.[key] === expectedBot[key]));
      }
      expectedBot = null;
    } else if (command.op === "action") require(command.playerNumber === 1);
    if (command.op === "prepare") { require(!started); continue; }
    if (command.op === "start") { require(!started && time === 0); started = true; engine(command); continue; }
    require(started);
    // Recorded ticks remain frequent; a forged transcript cannot omit the bot's whole turn.
    if (command.op === "state") require(time - previousTime <= 3000);
    const output = engine(command);
    previousTime = time;
    if (command.op === "state") {
      result = output.local.state.result;
      expectedBot = bot(time, output);
    }
  }
  require(started && result && !expectedBot);
  return result;
}
