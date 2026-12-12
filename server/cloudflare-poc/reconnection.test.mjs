import assert from "node:assert/strict";
import test from "node:test";
import { WebSocketProbe } from "./src/index.mjs";
import { cloneMatchBalance, DEFAULT_MATCH_DECK } from "./src/match-balance.mjs";
import { initializeCombatState } from "./src/match-engine.mjs";

function fixture(t) {
  const start = 1_000_000;
  t.mock.method(Date, "now", () => start);
  const clock = time => Date.now.mock.mockImplementation(() => start + time);
  const sockets = [];
  function peer(uid = null, playerNumber = null) {
    let attachment = { uid, playerNumber, matchId: playerNumber ? "match-original" : null };
    const sent = [];
    const socket = {
      sent, readyState: WebSocket.OPEN,
      serializeAttachment(value) { attachment = structuredClone(value); },
      deserializeAttachment() { return structuredClone(attachment); },
      send(data) { sent.push(JSON.parse(data)); },
      close() { this.readyState = WebSocket.CLOSED; }
    };
    sockets.push(socket);
    return socket;
  }
  const map = {
    seed: "resume-fixture", width: 1000, height: 1000,
    path: { points: [{ x: 500, y: 950 }, { x: 500, y: 50 }], cumLen: [0, 900], totalLength: 900 },
    wallGates: { player1: { x: 500, y: 850 }, player2: { x: 500, y: 150 } },
    slots: []
  };
  const data = new Map([["match", initializeCombatState({
    matchId: "match-original", map, balance: cloneMatchBalance(),
    players: [1, 2].map(playerNumber => ({
      uid: "user-" + playerNumber, nickname: "Jugador " + playerNumber, playerNumber, deck: DEFAULT_MATCH_DECK
    }))
  }, start)]]);
  const worker = new WebSocketProbe({
    getWebSockets: () => sockets,
    storage: {
      get: async key => structuredClone(data.get(key)),
      put: async (key, value) => data.set(key, structuredClone(value)),
      delete: async key => data.delete(key),
      setAlarm: async () => {},
      deleteAlarm: async () => {}
    }
  }, {}, async token => ({ uid: token }));
  const one = peer("user-1", 1), two = peer("user-2", 2);
  async function drop(socket, time) {
    clock(time);
    socket.close();
    await worker.webSocketClose(socket);
  }
  async function resume(uid, time) {
    clock(time);
    const socket = peer();
    await worker.webSocketMessage(socket, JSON.stringify({
      type: "auth", token: uid, resumeMatchId: "match-original"
    }));
    return socket;
  }
  return { one, two, drop, resume, clock, worker, data };
}

test("authenticated return restores the current map, deck, units, clock and position", async t => {
  const { one, two, drop, resume, worker, clock } = fixture(t);
  const order = JSON.stringify({ type: "deploy_troop", card: "espadachin", position: 100, actionId: "move-1" });
  await worker.webSocketMessage(one, order);
  await drop(one, 1_000);
  clock(7_000);
  await worker.alarm();
  assert.equal(two.sent.findLast(message => message.type === "match.state").state.elapsedMatchMs, 7_000);
  const replacement = await resume("user-1", 8_000);
  const restored = replacement.sent.at(-1);
  assert.equal(restored.type, "match.resumed");
  assert.equal(restored.playerNumber, 1);
  assert.equal(restored.opponentNickname, "Jugador 2");
  assert.equal(restored.state.elapsedMatchMs, 8_000);
  assert.equal(restored.map.seed, "resume-fixture");
  assert.deepEqual(restored.deck, DEFAULT_MATCH_DECK);
  assert.equal(restored.state.troops.length, 3);
  assert.ok(restored.state.troops.every(troop => troop.pathDistance > 100));
  await worker.webSocketMessage(replacement, order);
  assert.equal(replacement.sent.findLast(message => message.type === "match.state").state.troops.length, 3);
});

test("replacement closes the old socket and its late close does not start a deadline", async t => {
  const { one, resume, worker, data } = fixture(t);
  const replacement = await resume("user-1", 500);
  assert.equal(replacement.sent.at(-1).type, "match.resumed");
  assert.equal(one.readyState, WebSocket.CLOSED);
  await worker.webSocketClose(one);
  assert.equal(data.get("match").players[0].reconnectBy, null);
});

test("another authenticated account cannot read a snapshot or take a seat", async t => {
  const { one, resume } = fixture(t);
  const other = await resume("not-a-participant", 500);
  assert.deepEqual(other.sent, [{ type: "match.resume_rejected", code: "MATCH_NOT_AVAILABLE" }]);
  assert.equal(one.readyState, WebSocket.OPEN);
});

test("one player misses the deadline and the archived loss survives another match", async t => {
  const { one, two, drop, resume, clock, worker, data } = fixture(t);
  await drop(one, 1_000);
  clock(31_000);
  await worker.alarm();
  assert.equal(two.sent.findLast(message => message.type === "match.result").winnerPlayerNumber, 2);
  data.set("match", { matchId: "new-match", phase: "LOADING" });
  const reply = (await resume("user-1", 35_000)).sent.at(-1);
  assert.equal(reply.state.result.reason, "DISCONNECT_TIMEOUT");
  assert.equal(reply.state.result.elapsedMatchMs, 31_000);
  assert.equal(reply.state.result.winnerPlayerNumber, 2);
});

test("a player who has expired cannot resume while the second deadline is still open", async t => {
  const { one, two, drop, resume, data } = fixture(t);
  await drop(one, 1_000);
  await drop(two, 10_000);
  const late = await resume("user-1", 35_000);
  assert.deepEqual(late.sent, [{ type: "match.resume_rejected", code: "RESULT_PENDING" }]);
  assert.equal(data.get("match").phase, "IN_MATCH");
  const survivor = (await resume("user-2", 36_000)).sent.at(-1);
  assert.equal(survivor.state.result.reason, "DISCONNECT_TIMEOUT");
  assert.equal(survivor.state.result.winnerPlayerNumber, 2);
});

test("if both deadlines pass the match is cancelled and no rewards are scheduled", async t => {
  const { one, two, drop, resume, clock, worker, data } = fixture(t);
  await drop(one, 1_000);
  await drop(two, 10_000);
  clock(40_000);
  await worker.alarm();
  const reply = (await resume("user-1", 41_000)).sent.at(-1);
  assert.equal(reply.state.result.reason, "BOTH_DISCONNECTED");
  assert.equal(reply.state.result.winnerPlayerNumber, null);
  assert.equal(reply.state.result.profileRewardCoins, 0);
  assert.equal(data.has("pendingMatchRewards"), false);
});

test("a normal result before the deadline takes precedence over disconnection", async t => {
  const { one, drop, resume, data } = fixture(t);
  const match = data.get("match");
  match.balance.match.durationMs = 2_000;
  match.players[1].wallHealth = 0;
  await drop(one, 1_000);
  const reply = (await resume("user-1", 32_000)).sent.at(-1);
  assert.equal(reply.state.result.reason, "SUDDEN_DEATH_WALL");
  assert.equal(reply.state.result.winnerPlayerNumber, 1);
});

test("a silent connection becomes disconnected even without a close notification", async t => {
  const { one, two, resume, clock, worker, data } = fixture(t);
  one.serializeAttachment({ ...one.deserializeAttachment(), tracksPresence: true, lastPresenceAt: Date.now() });
  clock(12_000);
  await worker.alarm();
  assert.equal(one.readyState, WebSocket.CLOSED);
  assert.equal(data.get("match").players[0].reconnectBy, 1_042_000);
  assert.equal(two.sent.findLast(message => message.type === "match.state").state.phase, "IN_MATCH");
  const replacement = await resume("user-1", 15_000);
  assert.equal(replacement.sent.at(-1).state.elapsedMatchMs, 15_000);
  assert.equal(data.get("match").players[0].reconnectBy, null);
});
