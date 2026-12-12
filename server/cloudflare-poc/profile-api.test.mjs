import { makeSoloProof } from "./test-support/solo-fixture.mjs";
import assert from "node:assert/strict";
import { generateKeyPairSync } from "node:crypto";
import { test } from "node:test";
import { handleProfileApi, settleSoloProfile, loadMatchProfiles, ProfileApiError } from "./src/profile-api.mjs";
import { WebSocketProbe } from "./src/index.mjs";

test("profile API reserves nicknames atomically and enforces the cooldown", async () => {
  const originalFetch = globalThis.fetch;
  const docs = new Map();
  let revision = 0;
  let conflictOnFirstCreate = true;
  let batchReadSequence = 0;
  const { privateKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
  const env = {
    FIREBASE_PROJECT_ID: "fortrush-test",
    FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({
      project_id: "fortrush-test",
      client_email: "worker-test@fortrush-test.iam.gserviceaccount.com",
      private_key: privateKey.export({ type: "pkcs8", format: "pem" }).toString(),
      token_uri: "https://oauth2.googleapis.com/token"
    })
  };
  const documentName = (collection, id) => `projects/fortrush-test/databases/(default)/documents/${collection}/${id}`;
  const firestoreValue = (value) => typeof value === "string" ? { stringValue: value }
    : typeof value === "number" ? { integerValue: String(value) }
      : value === null ? { nullValue: null } : value;

  globalThis.fetch = async (input, init = {}) => {
    const url = String(input);
    if (url === "https://oauth2.googleapis.com/token") return Response.json({ access_token: "test-token", expires_in: 3600 });
    if (url.endsWith("/documents:beginTransaction") || url.endsWith("/documents:rollback")) return Response.json({ transaction: "test-tx" });
    if (url.endsWith("/documents:batchGet")) {
      const { documents } = JSON.parse(init.body);
      const lines = documents.map((name) => docs.has(name) ? { found: structuredClone(docs.get(name)) } : { missing: name });
      batchReadSequence += 1;
      return batchReadSequence % 2 === 1
        ? Response.json(lines)
        : new Response(lines.map(JSON.stringify).join("\n"));
    }
    if (url.endsWith("/documents:commit")) {
      const { writes } = JSON.parse(init.body);
      if (conflictOnFirstCreate) {
        const create = writes.find((write) => write.update && write.currentDocument?.exists === false);
        if (create) {
          conflictOnFirstCreate = false;
          const name = create.update.name;
          const document = { name, fields: structuredClone(create.update.fields) };
          for (const transform of create.updateTransforms ?? []) {
            if (transform.setToServerValue === "REQUEST_TIME") document.fields[transform.fieldPath] = { timestampValue: new Date().toISOString() };
          }
          document.updateTime = new Date(Date.now() + ++revision).toISOString();
          docs.set(name, document);
          return Response.json({ error: { status: "ALREADY_EXISTS" } }, { status: 409 });
        }
      }
      const next = new Map(docs);
      for (const write of writes) {
        const name = write.update?.name ?? write.delete;
        const existing = next.get(name);
        if (write.currentDocument?.exists === false && existing) return Response.json({ error: { status: "ABORTED" } }, { status: 409 });
        if (write.currentDocument?.exists === true && !existing) return Response.json({ error: { status: "ABORTED" } }, { status: 409 });
        if (write.currentDocument?.updateTime && existing?.updateTime !== write.currentDocument.updateTime) return Response.json({ error: { status: "ABORTED" } }, { status: 409 });
        if (write.delete) { next.delete(name); continue; }
        const document = existing ? structuredClone(existing) : { name, fields: {} };
        for (const key of write.updateMask?.fieldPaths ?? Object.keys(write.update.fields)) {
          const value = write.update.fields[key];
          if (value === undefined) delete document.fields[key];
          else document.fields[key] = value;
        }
        for (const transform of write.updateTransforms ?? []) {
          if (transform.setToServerValue === "REQUEST_TIME") document.fields[transform.fieldPath] = { timestampValue: new Date().toISOString() };
        }
        document.updateTime = new Date(Date.now() + ++revision).toISOString();
        next.set(name, document);
      }
      docs.clear();
      for (const [name, document] of next) docs.set(name, document);
      return Response.json({ commitTime: new Date().toISOString() });
    }
    throw new Error(`Unexpected fetch: ${url}`);
  };

  const call = (uid, method, pathname, body) => handleProfileApi(
    new Request(`https://worker.test${pathname}`, {
      method,
      ...(body ? { headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) } : {})
    }), env, uid, `${uid}@example.test`
  );

  try {
    const empty = await call("alice", "GET", "/api/profile/me");
    assert.equal(empty.nickname, null);
    const initial = await call("alice", "PUT", "/api/profile/nickname", { nickname: "Guerrera" });
    assert.equal(initial.nickname, "Guerrera");
    assert.equal(initial.lastNicknameChangeAt, null);

    const renamed = await call("alice", "PUT", "/api/profile/nickname", { nickname: "Capitana" });
    assert.equal(renamed.nickname, "Capitana");
    assert.ok(renamed.lastNicknameChangeAt);
    await assert.rejects(
      call("alice", "PUT", "/api/profile/nickname", { nickname: "Fortaleza" }),
      (error) => error instanceof ProfileApiError && error.code === "NICKNAME_COOLDOWN"
    );

    const userName = documentName("Usuarios", "alice");
    const alice = docs.get(userName);
    alice.fields.monedas = firestoreValue(25);
    alice.fields.campoExtra = firestoreValue("se conserva");
    alice.fields.fechaUltimoCambioApodo = { timestampValue: new Date(Date.now() - 8 * 24 * 60 * 60 * 1000).toISOString() };
    alice.updateTime = new Date().toISOString();
    docs.set(userName, alice);

    const changed = await call("alice", "PUT", "/api/profile/nickname", { nickname: "Fortaleza" });
    assert.equal(changed.nickname, "Fortaleza");
    assert.equal(docs.get(userName).fields.monedas.integerValue, "25");
    assert.equal(docs.get(userName).fields.campoExtra.stringValue, "se conserva");
    assert.equal(docs.has(documentName("Apodos", "capitana")), false);
    assert.equal(docs.get(documentName("Apodos", "fortaleza")).fields.uid.stringValue, "alice");

    await call("bob", "GET", "/api/profile/me");
    await assert.rejects(
      call("bob", "PUT", "/api/profile/nickname", { nickname: "Fortaleza" }),
      (error) => error instanceof ProfileApiError && error.code === "NICKNAME_TAKEN"
    );
    const operation = (uid, action, id, card, expectedCopies) => call(uid, "POST", "/api/profile/progression", {
      action, requestId: "00000000-0000-4000-8000-" + String(id).padStart(12, "0"), card, expectedCopies
    });
    const gift = await operation("alice", "daily", 1);
    assert.equal(gift.earned, 100);
    assert.equal(gift.progression.coins, 125);
    assert.deepEqual(await operation("alice", "daily", 1), gift);
    await assert.rejects(operation("alice", "daily", 2), error => error.code === "DAILY_ALREADY_CLAIMED");
    await assert.rejects(operation("alice", "chest", 3), error => error.code === "CHEST_NOT_ENOUGH_COINS");
    const funded = docs.get(userName);
    funded.fields.monedas = firestoreValue(300);
    funded.fields.progresoCartas = firestoreValue(JSON.stringify({ ariete: { level: 1, copies: 20 } }));
    const [opened, retry] = await Promise.all([operation("alice", "chest", 4), operation("alice", "chest", 4)]);
    assert.equal(opened.loot.length, 5);
    assert.equal(opened.progression.coins, 150);
    assert.deepEqual(retry, opened);
    assert.deepEqual(opened.progression.upgradeCosts, [5, 10, 15, 20]);
    await assert.rejects(operation("alice", "upgrade", 6, "ariete"), error => error.code === "UPGRADE_APP_OUTDATED");
    await assert.rejects(operation("alice", "upgrade", 7, "ariete", 10), error => error.code === "UPGRADE_COST_CHANGED");
    const upgraded = await operation("alice", "upgrade", 5, "ariete", 5);
    assert.equal(upgraded.progression.cards.ariete.level, 2);
    assert.equal(upgraded.progression.cards.ariete.copies, 15 + opened.loot.filter(id => id === "ariete").length);
    assert.deepEqual(await operation("alice", "upgrade", 5, "ariete", 5), upgraded);
    await assert.rejects(operation("alice", "upgrade", 8, "ariete", 5), error => error.code === "UPGRADE_COST_CHANGED");
    const profiles = await loadMatchProfiles(env, ["alice", "bob"]);
    assert.equal(profiles.alice.cardLevels.ariete, 2);
    assert.deepEqual(profiles.bob.cardLevels, {});
    assert.equal(docs.get(userName).fields.campoExtra.stringValue, "se conserva");

    await call("bob", "PUT", "/api/profile/nickname", { nickname: "Vigía" });
    const friendsPath = "/api/profile/friends";
    const aliceDirectory = await call("alice", "GET", friendsPath);
    const bobDirectory = await call("bob", "GET", friendsPath);
    assert.match(aliceDirectory.code, /^[0-9A-F]{10}$/);
    assert.notEqual(aliceDirectory.code, bobDirectory.code);
    assert.deepEqual(aliceDirectory.friends, []);
    assert.deepEqual(await call("alice", "GET", friendsPath), aliceDirectory);
    await assert.rejects(call("alice", "POST", friendsPath, { code: aliceDirectory.code }), error => error.code === "FRIEND_SELF");
    await assert.rejects(call("alice", "POST", friendsPath, { code: "ZZ" }), error => error.code === "INVALID_FRIEND_CODE");
    await assert.rejects(call("alice", "POST", friendsPath, { code: "0000000000" }), error => error.code === "FRIEND_NOT_FOUND");
    const added = await call("alice", "POST", friendsPath, { code: bobDirectory.code.toLowerCase() });
    assert.deepEqual(added, { friend: { id: "bob", nickname: "Vigía" }, status: "PENDING" });
    assert.deepEqual(await call("alice", "POST", friendsPath, { code: bobDirectory.code }), added);
    assert.deepEqual((await call("bob", "GET", friendsPath)).friends, []);
    assert.deepEqual((await call("alice", "GET", friendsPath)).friends, []);
    assert.deepEqual((await call("bob", "GET", friendsPath)).requests, [{ id: "alice", nickname: "Fortaleza" }]);
    await assert.rejects(call("alice", "POST", friendsPath, { action: "accept", id: "bob" }), error => error.code === "FRIEND_REQUEST_NOT_FOUND");
    await call("bob", "POST", friendsPath, {action: "decline", id: "alice"});
    assert.deepEqual((await call("bob", "GET", friendsPath)).requests, []);
    assert.deepEqual((await call("alice", "GET", friendsPath)).sent, []);
    await call("alice", "POST", friendsPath, { code: bobDirectory.code });
    await call("bob", "POST", friendsPath, {action: "accept", id: "alice"});
    await call("bob", "POST", friendsPath, {action: "accept", id: "alice"});
    assert.deepEqual((await call("bob", "GET", friendsPath)).friends, [{ id: "alice", nickname: "Fortaleza" }]);
    assert.deepEqual((await call("alice", "GET", friendsPath)).friends, [added.friend]);
    assert.equal(docs.get(userName).fields.monedas.integerValue, "150");

    await call("offline-user", "GET", "/api/profile/me");
    const offlineName = documentName("Usuarios", "offline-user");
    docs.get(offlineName).fields.monedas = firestoreValue(300);
    const prepared = await call("offline-user", "GET", "/api/profile/offline-chests");
    assert.ok(prepared.tickets.length >= 2);
    const [ticket1, ticket2] = prepared.tickets;
    assert.equal(docs.get(offlineName).fields.monedas.integerValue, "300");
    const open1 = await call("offline-user", "POST", "/api/profile/progression", { action: "chest", requestId: ticket1.requestId });
    assert.deepEqual(open1.loot, ticket1.loot);
    assert.deepEqual(await call("offline-user", "POST", "/api/profile/progression", { action: "chest", requestId: ticket1.requestId }), open1);
    const open2 = await call("offline-user", "POST", "/api/profile/progression", { action: "chest", requestId: ticket2.requestId });
    assert.deepEqual(open2.loot, ticket2.loot);
    assert.equal(open2.progression.coins, 0);
    assert.equal(Object.values(open2.progression.cards).reduce((sum, item) => sum + item.copies, 0), 10);

    function socket(uid) {
      let attachment = { uid };
      return {
        readyState: WebSocket.OPEN, send() {},
        deserializeAttachment: () => attachment,
        serializeAttachment: value => { attachment = value; }
      };
    }
    const first = socket("alice"), second = socket("bob"), general = socket("general");
    const matchStorage = new Map();
    const probe = new WebSocketProbe({
      getWebSockets: () => [first, second, general],
      storage: {
        get: async key => matchStorage.get(key),
        put: async (key, value) => matchStorage.set(key, value),
        setAlarm: async () => {}
      }
    }, env);
    const deck = ["ariete", "espadachin", "arrow_tower", "cannon_tower"];
    await probe.joinQueue(first, first.deserializeAttachment(), { requestId: "invalid", deck, targetUid: "general" });
    assert.equal(matchStorage.has("queue"), false);
    await probe.joinQueue(first, first.deserializeAttachment(), { requestId: "alice", deck, targetUid: "bob", cardLevels: { ariete: 5 } });
    await probe.joinQueue(general, general.deserializeAttachment(), { requestId: "general", deck });
    assert.equal(matchStorage.has("match"), false);
    await probe.joinQueue(second, second.deserializeAttachment(), { requestId: "bob", deck, targetUid: "alice", cardLevels: { ariete: 5 } });
    assert.deepEqual(matchStorage.get("match").players.map(player => player.uid), ["alice", "bob"]);
    assert.deepEqual(matchStorage.get("queue").map(entry => entry.uid), ["general"]);
    assert.deepEqual(matchStorage.get("match").players.map(player => player.cardLevels), [{ ariete: 2 }, {}]);

    await call("solo-user", "GET", "/api/profile/me");
    const soloName = "projects/fortrush-test/databases/(default)/documents/Usuarios/solo-user";
    const soloDoc = docs.get(soloName);
    const { proof } = makeSoloProof();
    soloDoc.fields.progresoCartas = firestoreValue(JSON.stringify({ariete: {level: 5, copies: 0}, espadachin: {level: 5, copies: 0}}));
    const beforeSolo = Number(soloDoc.fields.monedas.integerValue);
    const earned = await settleSoloProfile(env, "solo-user", proof);
    assert.equal(earned.coinsAwarded, 250);
    assert.equal(earned.progression.coins, beforeSolo + 250);
    const repeated = await settleSoloProfile(env, "solo-user", proof);
    assert.equal(repeated.progression.coins, earned.progression.coins);
    await assert.rejects(settleSoloProfile(env, "solo-user", {...proof, coins: 9999}), error => error.code === "SOLO_RESULT_CONFLICT");
    assert.equal(Number(docs.get(soloName).fields.monedas.integerValue), beforeSolo + 250);
    const loss = makeSoloProof(true).proof;
    loss.matchId = "solo-loss";
    assert.equal((await settleSoloProfile(env, "solo-user", loss)).coinsAwarded, 0);
  } finally {
    globalThis.fetch = originalFetch;
  }
});
