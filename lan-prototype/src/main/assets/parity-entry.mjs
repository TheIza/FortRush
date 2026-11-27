import { MATCH_BALANCE, cloneMatchBalance } from "./match-balance.mjs";
import {
  advanceCombat,
  createGameSnapshot,
  deployTroops,
  initializeCombatState,
  sellTower,
  surrenderMatch
} from "./match-engine.mjs";

function createMatch(testCase) {
  const match = {
    matchId: testCase.matchId,
    phase: "LOADING",
    balance: cloneMatchBalance(),
    map: testCase.map,
    players: [1, 2].map((playerNumber) => ({
      uid: `p${playerNumber}`,
      nickname: playerNumber === 1 ? "Uno" : "Dos",
      playerNumber,
      sequence: playerNumber,
      loaded: true,
      coinsAtLastUpdate: MATCH_BALANCE.economy.startingCoins,
      incomeAppliedThroughSecond: 0,
      coinsSpent: 0,
      processedActionIds: []
    })),
    towers: [],
    startedAtServerMs: null
  };
  initializeCombatState(match, testCase.startedAtServerMs);
  match.towers = (testCase.towers ?? []).map((tower) => ({ ...tower }));
  return match;
}

function applyAction(match, action, startedAtServerMs) {
  const nowMs = startedAtServerMs + action.atElapsedMs;
  switch (action.type) {
    case "deploy":
      return deployTroops(match, action.playerNumber, action.card, action.position, action.actionId, nowMs);
    case "sell":
      return sellTower(match, action.playerNumber, action.slotId, action.actionId, nowMs);
    case "surrender":
      return surrenderMatch(match, action.playerNumber, nowMs);
    default:
      throw new Error(`Unknown parity action: ${action.type}`);
  }
}

export function runParityTrace(testCase) {
  const match = createMatch(testCase);
  const steps = [...testCase.stepsMs].sort((a, b) => a - b);
  const actions = [...(testCase.actions ?? [])].sort((a, b) => a.atElapsedMs - b.atElapsedMs);
  const actionResults = [];
  const snapshots = [];
  let nextAction = 0;

  for (const elapsedMs of steps) {
    while (nextAction < actions.length && actions[nextAction].atElapsedMs <= elapsedMs) {
      const action = actions[nextAction++];
      advanceCombat(match, testCase.startedAtServerMs + action.atElapsedMs);
      actionResults.push({
        actionId: action.actionId ?? null,
        result: applyAction(match, action, testCase.startedAtServerMs)
      });
    }
    advanceCombat(match, testCase.startedAtServerMs + elapsedMs);
    snapshots.push(createGameSnapshot(match, 1, testCase.startedAtServerMs + elapsedMs));
  }

  return {
    id: testCase.id,
    actionResults,
    snapshots,
    players: match.players.map((player) => ({
      playerNumber: player.playerNumber,
      coinsAtLastUpdate: player.coinsAtLastUpdate,
      coinsSpent: player.coinsSpent,
      wallHealth: player.wallHealth,
      castleHealth: player.castleHealth,
      wallBreakRewardGranted: player.wallBreakRewardGranted
    })),
    towers: match.towers,
    projectiles: match.projectiles,
    game: {
      phase: match.phase,
      lastAdvancedElapsedMs: match.game.lastAdvancedElapsedMs,
      nextEntityId: match.game.nextEntityId,
      randomState: match.game.randomState,
      result: match.game.result
    }
  };
}
