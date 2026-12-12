import assert from "node:assert/strict";
import test from "node:test";
import { WebSocketProbe } from "./src/index.mjs";
import { createSharedMap } from "./src/shared-map.mjs";
import { MATCH_BALANCE } from "./src/match-balance.mjs";
import { initializeCombatState, gateStation } from "./src/match-engine.mjs";

function makeSocket(uid = null) {
  let attachment = { uid, queueSequence: null, matchId: null, playerNumber: null };
  const messages = [];
  const closeCalls = [];
  const socket = {
    readyState: WebSocket.OPEN,
    send: (value) => messages.push(JSON.parse(value)),
    close: (code, reason) => closeCalls.push({ code, reason }),
    deserializeAttachment: () => attachment,
    serializeAttachment: (value) => { attachment = value; }
  };
  return { socket, messages, closeCalls, get attachment() { return attachment; } };
}

function makeContext(sockets) {
  const storage = new Map([
    ["queue", []],
    ["queueSequence", 0]
  ]);
  return {
    storage,
    context: {
      storage: {
        get: async (key) => storage.get(key),
        put: async (key, value) => { storage.set(key, value); },
        delete: async (key) => storage.delete(key),
        deleteAlarm: async () => storage.delete("alarm"),
        setAlarm: async (at) => storage.set("alarm", at)
      },
      getWebSockets: () => sockets
    }
  };
}

test("two distinct Firebase UIDs create one match and receive its same ID", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket();
  const { context, storage } = makeContext([first.socket, second.socket]);
  const probe = new WebSocketProbe(context, { FIREBASE_PROJECT_ID: "test-project" }, async (token) => {
    assert.equal(token, "firebase-token-two");
    return { uid: "uid-two" };
  });

  await probe.authenticate(second.socket, second.attachment, { type: "auth", token: "firebase-token-two" });
  assert.equal(second.messages[0].type, "auth.ok");
  assert.equal(second.messages[0].onlineProtocol, 1);
  assert.equal(second.attachment.uid, "uid-two");

  await probe.joinQueue(first.socket, first.attachment, { requestId: "join-one" });
  await probe.joinQueue(second.socket, second.attachment, { requestId: "join-two" });

  const match = storage.get("match");
  assert.ok(match.matchId);
  assert.equal(match.players.length, 2);
  assert.deepEqual(match.players.map((player) => player.uid), ["uid-one", "uid-two"]);
  assert.deepEqual(match.players.map((player) => player.playerNumber), [1, 2]);

  const matchFound = [...first.messages, ...second.messages].filter((message) => message.type === "match.found");
  assert.equal(matchFound.length, 2);
  assert.deepEqual(new Set(matchFound.map((message) => message.matchId)), new Set([match.matchId]));
});

test("online fixes separate decks and uses the same balance and wall gates as LAN", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket("uid-two");
  const { context, storage } = makeContext([first.socket, second.socket]);
  const probe = new WebSocketProbe(context, {});
  const firstDeck = ["ariete", "exploradores", "frost_tower", "ballista_tower"];
  const secondDeck = ["espadachin", "escudero", "arrow_tower", "cannon_tower"];

  await probe.joinQueue(first.socket, first.attachment, { requestId: "invalid", deck: ["ariete", "ariete", "frost_tower", "ballista_tower"] });
  assert.equal(first.messages.at(-1).code, "INVALID_DECK");
  assert.deepEqual(storage.get("queue"), []);
  await probe.joinQueue(first.socket, first.attachment, { requestId: "one", deck: firstDeck });
  await probe.joinQueue(second.socket, second.attachment, { requestId: "two", deck: secondDeck });
  for (const [peer, id] of [[first, "one"], [second, "two"]]) {
    await probe.markLoaded(peer.socket, peer.attachment, { requestId: id });
  }
  for (let second = 0; second < 3; second++) await probe.alarm();
  const startFirst = first.messages.find(message => message.type === "game_start");
  const startSecond = second.messages.find(message => message.type === "game_start");
  assert.deepEqual(startFirst.deck, firstDeck);
  assert.deepEqual(startSecond.deck, secondDeck);
  assert.deepEqual(startFirst.map, startSecond.map);
  assert.deepEqual(startFirst.balance, MATCH_BALANCE);
  const match = storage.get("match");
  const { path, wallGates, slots } = match.map;
  assert.equal(match.wallStations.player1, gateStation(path, wallGates.player1));
  assert.equal(match.wallStations.player2, gateStation(path, wallGates.player2));

  const slotId = slots.find(slot => slot.owner === "player1").id;
  await probe.buildTower(first.socket, first.attachment, { actionId: "foreign-tower", slotId, card: "arrow_tower" });
  assert.equal(first.messages.at(-1).reason, "CARD_NOT_IN_DECK");
  await probe.deployTroop(first.socket, first.attachment, { actionId: "foreign-troop", card: "escudero", position: 0.1 });
  assert.equal(first.messages.at(-1).reason, "CARD_NOT_IN_DECK");
  assert.equal(match.players[0].coinsSpent, 0);
  await probe.buildTower(first.socket, first.attachment, { actionId: "own-tower", slotId, card: "frost_tower" });
  assert.equal(match.towers[0].card, "frost_tower");
  assert.equal(match.players[0].coinsSpent, MATCH_BALANCE.cards.towers.frost_tower.cost);
});

test("authentication rejects a second socket for the same Firebase UID", async () => {
  const first = makeSocket("uid-one");
  const duplicate = makeSocket();
  const { context } = makeContext([first.socket, duplicate.socket]);
  const probe = new WebSocketProbe(context, { FIREBASE_PROJECT_ID: "test-project" }, async () => ({ uid: "uid-one" }));

  await probe.authenticate(duplicate.socket, duplicate.attachment, { type: "auth", token: "duplicate-token" });

  assert.equal(duplicate.messages.length, 1);
  assert.deepEqual(duplicate.messages[0], {
    type: "error",
    code: "ALREADY_CONNECTED",
    message: "Esta cuenta ya está conectada a la prueba."
  });
  assert.deepEqual(duplicate.closeCalls, [{ code: 1008, reason: "Duplicate account" }]);
  assert.equal(duplicate.attachment.uid, null);
});

test("a third player waits behind the active pair and can cancel without affecting them", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket("uid-two");
  const third = makeSocket("uid-three");
  const { context, storage } = makeContext([first.socket, second.socket, third.socket]);
  const probe = new WebSocketProbe(context, {});

  await probe.joinQueue(first.socket, first.attachment, { requestId: "first" });
  await probe.joinQueue(second.socket, second.attachment, { requestId: "second" });
  const matchId = storage.get("match").matchId;
  await probe.joinQueue(third.socket, third.attachment, { requestId: "third" });

  assert.equal(storage.get("match").matchId, matchId);
  assert.deepEqual(storage.get("queue"), [{ uid: "uid-three", sequence: 3 }]);
  assert.ok(third.messages.some((message) => message.type === "queue.waiting" && message.position === 1));
  assert.equal(third.messages.some((message) => message.type === "match.found"), false);

  await probe.cancelQueue(third.socket, third.attachment, { requestId: "cancel-third" });

  assert.deepEqual(storage.get("queue"), []);
  assert.equal(storage.get("match").matchId, matchId);
  assert.ok(third.messages.some((message) => message.type === "queue.cancelled"));
  assert.ok(first.messages.some((message) => message.type === "match.found"));
  assert.ok(second.messages.some((message) => message.type === "match.found"));
});

test("a countdown is sent only to the two players in that match", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket("uid-two");
  const third = makeSocket("uid-three");
  const { context } = makeContext([first.socket, second.socket, third.socket]);
  const probe = new WebSocketProbe(context, {});

  await probe.joinQueue(first.socket, first.attachment, { requestId: "first" });
  await probe.joinQueue(second.socket, second.attachment, { requestId: "second" });
  await probe.joinQueue(third.socket, third.attachment, { requestId: "third" });
  await probe.markLoaded(first.socket, first.attachment, {});
  await probe.markLoaded(second.socket, second.attachment, {});

  assert.ok(first.messages.some(message => message.type === "match.countdown"));
  assert.ok(second.messages.some(message => message.type === "match.countdown"));
  assert.equal(third.messages.some(message => message.type === "match.countdown"), false);
  assert.equal(third.messages.some(message => message.type === "game_start"), false);
});

test("a pre-start disconnect requeues its opponent before existing waiters", async () => {
  const players = [1, 2, 3].map(number => makeSocket(`uid-${number}`));
  const { context, storage } = makeContext(players.map(player => player.socket));
  const probe = new WebSocketProbe(context, {});

  for (const [index, player] of players.entries()) {
    await probe.joinQueue(player.socket, player.attachment, { requestId: `join-${index}` });
  }
  players[0].socket.readyState = WebSocket.CLOSED;
  await probe.webSocketClose(players[0].socket);

  const replacementMatch = storage.get("match");
  assert.deepEqual(replacementMatch.players.map(player => player.uid), ["uid-2", "uid-3"]);
  assert.deepEqual(storage.get("queue"), []);
  assert.ok(players[1].messages.some(message => message.type === "match.cancelled" && message.requeued));
});

test("a stale pre-combat match cannot block the lobby after a Worker upgrade", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket("uid-two");
  const { context, storage } = makeContext([first.socket, second.socket]);
  storage.set("match", { matchId: "legacy", phase: "IN_MATCH", players: [] });
  const probe = new WebSocketProbe(context, {});

  await probe.joinQueue(first.socket, first.attachment, { requestId: "first" });
  await probe.joinQueue(second.socket, second.attachment, { requestId: "second" });

  assert.equal(storage.get("match").phase, "LOADING");
  assert.ok(first.messages.some(message => message.type === "match.found"));
  assert.ok(second.messages.some(message => message.type === "match.found"));
});

test("a loading match with a disconnected player requeues its live opponent first", async () => {
  const survivor = makeSocket("uid-one");
  const waitingOne = makeSocket("uid-three");
  const waitingTwo = makeSocket("uid-four");
  survivor.socket.serializeAttachment({ ...survivor.attachment, matchId: "orphaned", playerNumber: 1, queueSequence: null });
  const { context, storage } = makeContext([survivor.socket, waitingOne.socket, waitingTwo.socket]);
  storage.set("match", {
    matchId: "orphaned", phase: "LOADING", players: [
      { uid: "uid-one", sequence: 1, playerNumber: 1, loaded: true },
      { uid: "uid-two", sequence: 2, playerNumber: 2, loaded: false }
    ]
  });
  storage.set("queue", [{ uid: "uid-three", sequence: 3 }, { uid: "uid-four", sequence: 4 }]);
  const probe = new WebSocketProbe(context, {});

  await probe.pairQueue(storage.get("queue"));

  assert.deepEqual(storage.get("match").players.map(player => player.uid), ["uid-one", "uid-three"]);
  assert.deepEqual(storage.get("queue"), [{ uid: "uid-four", sequence: 4 }]);
  assert.ok(survivor.messages.some(message => message.type === "match.cancelled" && message.requeued));
});

test("players already waiting are paired after the active match ends", async () => {
  const players = [1, 2, 3, 4].map(number => makeSocket(`uid-${number}`));
  const { context, storage } = makeContext(players.map(player => player.socket));
  const probe = new WebSocketProbe(context, {});

  for (const [index, player] of players.entries()) {
    await probe.joinQueue(player.socket, player.attachment, { requestId: `join-${index}` });
  }
  await probe.markLoaded(players[0].socket, players[0].attachment, {});
  await probe.markLoaded(players[1].socket, players[1].attachment, {});
  await probe.alarm();
  await probe.alarm();
  await probe.alarm();
  await probe.surrenderMatch(players[0].socket, players[0].attachment, { actionId: "surrender" });

  assert.equal(storage.get("match").phase, "LOADING");
  assert.deepEqual(storage.get("match").players.map(player => player.uid), ["uid-3", "uid-4"]);
  assert.deepEqual(storage.get("queue"), []);
  assert.ok(players[0].messages.some(message => message.type === "match.result"));
  assert.ok(players[1].messages.some(message => message.type === "match.result"));
});

test("loading timeout requeues the player who loaded at their original sequence", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket("uid-two");
  const match = {
    matchId: "loading-timeout",
    phase: "LOADING",
    loadingDeadlineMs: Date.now() - 1,
    players: [
      { uid: "uid-one", sequence: 4, playerNumber: 1, loaded: true },
      { uid: "uid-two", sequence: 5, playerNumber: 2, loaded: false }
    ]
  };
  first.socket.serializeAttachment({ ...first.attachment, queueSequence: null, matchId: match.matchId, playerNumber: 1 });
  second.socket.serializeAttachment({ ...second.attachment, queueSequence: null, matchId: match.matchId, playerNumber: 2 });
  const stored = new Map([["match", match], ["queue", []]]);
  const context = {
    storage: {
      get: async (key) => stored.get(key),
      put: async (key, value) => { stored.set(key, value); },
      setAlarm: async () => {}
    },
    getWebSockets: () => [first.socket, second.socket]
  };
  const probe = new WebSocketProbe(context, {});

  await probe.alarm();

  assert.equal(stored.get("match"), null);
  assert.deepEqual(stored.get("queue"), [{ uid: "uid-one", sequence: 4 }]);
  assert.equal(first.messages.at(-1).type, "queue.waiting");
  assert.ok(first.messages.some((message) => message.type === "match.cancelled" && message.requeued));
  assert.ok(second.messages.some((message) => message.type === "match.cancelled" && !message.requeued));
  assert.equal(first.attachment.queueSequence, 4);
  assert.equal(second.attachment.queueSequence, null);
});

test("both loaded players receive the same game start after the shared countdown", async () => {
  const first = makeSocket("uid-one");
  const second = makeSocket("uid-two");
  const map = createSharedMap("loaded-countdown-map");
  const match = {
    matchId: "loaded-countdown-match",
    balance: null,
    phase: "LOADING",
    countdown: 0,
    loadingDeadlineMs: Date.now() + 30_000,
    map,
    towers: [],
    startedAtServerMs: null,
    players: [
      { uid: "uid-one", sequence: 1, playerNumber: 1, loaded: false, coinsSpent: 0, processedActionIds: [] },
      { uid: "uid-two", sequence: 2, playerNumber: 2, loaded: false, coinsSpent: 0, processedActionIds: [] }
    ]
  };
  first.socket.serializeAttachment({ ...first.attachment, matchId: match.matchId, playerNumber: 1 });
  second.socket.serializeAttachment({ ...second.attachment, matchId: match.matchId, playerNumber: 2 });
  const stored = new Map([["match", match]]);
  const alarms = [];
  const context = {
    storage: {
      get: async (key) => stored.get(key),
      put: async (key, value) => { stored.set(key, value); },
      setAlarm: async (timestamp) => { alarms.push(timestamp); }
    },
    getWebSockets: () => [first.socket, second.socket]
  };
  const probe = new WebSocketProbe(context, {});

  await probe.markLoaded(first.socket, first.attachment, { requestId: "load-one" });
  assert.equal(match.phase, "LOADING");
  await probe.markLoaded(second.socket, second.attachment, { requestId: "load-two" });
  assert.equal(match.phase, "COUNTDOWN");
  assert.equal(match.countdown, 3);
  assert.ok(first.messages.some((message) => message.type === "match.countdown" && message.seconds === 3));
  assert.ok(second.messages.some((message) => message.type === "match.countdown" && message.seconds === 3));

  await probe.alarm();
  await probe.alarm();
  await probe.alarm();

  assert.equal(match.phase, "IN_MATCH");
  const firstStart = first.messages.find((message) => message.type === "game_start");
  const secondStart = second.messages.find((message) => message.type === "game_start");
  assert.ok(firstStart);
  assert.ok(secondStart);
  assert.equal(firstStart.state.viewerPlayerNumber, 1);
  assert.equal(secondStart.state.viewerPlayerNumber, 2);
  const firstSharedStart = structuredClone(firstStart);
  const secondSharedStart = structuredClone(secondStart);
  firstSharedStart.state.viewerPlayerNumber = 0;
  secondSharedStart.state.viewerPlayerNumber = 0;
  assert.deepEqual(firstSharedStart, secondSharedStart);
  assert.deepEqual(firstStart.map, map);
  assert.ok(alarms.length >= 3);
});

test("queued players recover a lobby stranded by legacy sudden death", async () => {
  const a = makeSocket("new-one"), b = makeSocket("new-two");
  const { context, storage } = makeContext([a.socket, b.socket]);
  const probe = new WebSocketProbe(context, {});
  const old = { matchId: "stuck", balance: structuredClone(MATCH_BALANCE), map: createSharedMap("stuck-map"),
    players: [{uid: "old-one", playerNumber: 1}, {uid: "old-two", playerNumber: 2}] };
  initializeCombatState(old, Date.now() - 300000);
  old.phase = "SUDDEN_DEATH";
  old.game.lastAdvancedElapsedMs = old.balance.match.durationMs + old.balance.match.suddenDeathDurationMs;
  old.game.suddenDeathStartedElapsedMs = old.balance.match.durationMs + 37;
  storage.set("match", old);
  await probe.joinQueue(a.socket, a.attachment, {requestId: "join-a"});
  await probe.joinQueue(b.socket, b.attachment, {requestId: "join-b"});
  assert.equal(storage.get("match").phase, "LOADING");
  assert.notEqual(storage.get("match").matchId, "stuck");
  assert.ok(a.messages.some(msg => msg.type === "match.found"));
  assert.ok(b.messages.some(msg => msg.type === "match.found"));
});
