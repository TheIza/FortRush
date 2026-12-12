import { createLanEngine } from "../src/lan-engine.mjs";
import { soloBot, SOLO_BOT_DECK } from "../src/solo-replay.mjs";

export function makeSoloProof(surrender = false) {
  const deck = ["ariete", "espadachin", "frost_tower", "ballista_tower"];
  const levels = { ariete: 5, espadachin: 5 };
  const matchId = "solo-test-reward", seed = "solo-verified-seed";
  const engine = createLanEngine(matchId, seed, deck, SOLO_BOT_DECK, levels);
  const commands = [];
  const execute = command => { commands.push(command); return engine(command); };
  const setup = execute({ op: "prepare" });
  const bot = soloBot(setup);
  execute({ op: "start" });
  let latest;
  for (let time = 0; time <= 246000; time += 100) {
    latest = execute({ op: "state", time });
    if (latest.local.state.result) break;
    const decision = bot(time, latest);
    if (decision) execute({ op: "action", time, playerNumber: 2, action: decision });
    if (surrender && time === 100) execute({ op: "action", time: time + 1, playerNumber: 1,
      action: { kind: "surrender", actionId: "surrender" } });
    if (!surrender && time % 1500 === 0) {
      for (const card of ["ariete", "espadachin"]) execute({ op: "action", time: time + 1, playerNumber: 1,
        action: { kind: "deploy", card, actionId: "player-" + card + "-" + time, position: setup.map.path.totalLength * .47 } });
    }
  }
  return { proof: { matchId, seed, deck, levels, balanceVersion: setup.balance.version, commands }, result: latest.local.state.result };
}
