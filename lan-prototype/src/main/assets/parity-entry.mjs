import { MATCH_BALANCE, cloneMatchBalance } from "./match-balance.mjs";
import { initializeCombatState, deployTroops, advanceCombat, createGameSnapshot } from "./match-engine.mjs";

export function runParityTrace(testCase) {
  const match = {
    matchId: testCase.matchId,
    phase: "LOADING",
    balance: cloneMatchBalance(),
    map: testCase.map,
    players: [
      { uid: "p1", nickname: "Uno", playerNumber: 1, sequence: 1, loaded: true, coinsAtLastUpdate: MATCH_BALANCE.economy.startingCoins, incomeAppliedThroughSecond: 0, coinsSpent: 0, processedActionIds: [] },
      { uid: "p2", nickname: "Dos", playerNumber: 2, sequence: 2, loaded: true, coinsAtLastUpdate: MATCH_BALANCE.economy.startingCoins, incomeAppliedThroughSecond: 0, coinsSpent: 0, processedActionIds: [] }
    ],
    towers: [],
    startedAtServerMs: null
  };
  initializeCombatState(match, testCase.startedAtServerMs);
  match.towers.push({
    slotId: "p1-slot",
    ownerPlayerNumber: 1,
    card: "arrow_tower",
    cost: MATCH_BALANCE.cards.towers.arrow_tower.cost,
    nextShotAtElapsedMs: 0
  });
  const actions = [
    deployTroops(match, 1, "espadachin", 300, "parity-1", testCase.startedAtServerMs),
    deployTroops(match, 2, "escudero", 1100, "parity-2", testCase.startedAtServerMs)
  ];
  const snapshots = [];
  for (const elapsed of testCase.stepsMs) {
    advanceCombat(match, testCase.startedAtServerMs + elapsed);
    snapshots.push(createGameSnapshot(match, 1, testCase.startedAtServerMs + elapsed));
  }
  return {
    actions,
    snapshots,
    players: match.players.map(player => ({
      playerNumber: player.playerNumber,
      coinsAtLastUpdate: player.coinsAtLastUpdate,
      coinsSpent: player.coinsSpent,
      wallHealth: player.wallHealth,
      castleHealth: player.castleHealth
    })),
    game: {
      phase: match.phase,
      lastAdvancedElapsedMs: match.game.lastAdvancedElapsedMs,
      nextEntityId: match.game.nextEntityId,
      randomState: match.game.randomState,
      result: match.game.result
    }
  };
}
