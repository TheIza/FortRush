import { verifySoloReplay } from "./solo-replay.mjs";
import { importPKCS8, SignJWT } from "jose";
import { MATCH_BALANCE } from "./match-balance.mjs";
import { getNicknamePolicyMessage, validateNickname } from "../../src/nickname-policy.mjs";
import { applyProgression, progressionView, readCardProgress } from "./progression.mjs";

const FIRESTORE_SCOPE = "https://www.googleapis.com/auth/datastore";
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const FIRESTORE_URL = "https://firestore.googleapis.com/v1";
const COOLDOWN_MS = 7 * 24 * 60 * 60 * 1000;
let serviceTokenCache;

export class ProfileApiError extends Error {
  constructor(code, status, message, details = {}) {
    super(message);
    this.code = code;
    this.status = status;
    this.details = details;
  }
}

function docName(projectId, collection, id) {
  return `projects/${projectId}/databases/(default)/documents/${collection}/${id}`;
}

function readField(document, key) {
  const value = document?.fields?.[key];
  if (!value) return null;
  if (Object.hasOwn(value, "stringValue")) return value.stringValue;
  if (Object.hasOwn(value, "integerValue")) return Number(value.integerValue);
  if (Object.hasOwn(value, "doubleValue")) return value.doubleValue;
  if (Object.hasOwn(value, "booleanValue")) return value.booleanValue;
  if (Object.hasOwn(value, "timestampValue")) return value.timestampValue;
  if (Object.hasOwn(value, "nullValue")) return null;
  return null;
}

function encodeField(value) {
  if (value === null || value === undefined) return { nullValue: null };
  if (typeof value === "string") return { stringValue: value };
  if (typeof value === "boolean") return { booleanValue: value };
  if (Number.isInteger(value)) return { integerValue: String(value) };
  if (typeof value === "number") return { doubleValue: value };
  throw new TypeError("Unsupported Firestore field value");
}

function encodeFields(fields) {
  return Object.fromEntries(Object.entries(fields).map(([key, value]) => [key, encodeField(value)]));
}

function decodeProfile(document, now = Date.now()) {
  const rawNickname = readField(document, "apodo") ?? "";
  const checked = validateNickname(rawNickname);
  const nickname = checked.ok ? checked.nickname : null;
  const normalized = nickname ? checked.normalized : null;
  const lastChangedAt = readField(document, "fechaUltimoCambioApodo");
  const changedMillis = typeof lastChangedAt === "string" ? Date.parse(lastChangedAt) : null;
  const availableAt = Number.isFinite(changedMillis) ? changedMillis + COOLDOWN_MS : null;
  return {
    nickname,
    nicknameNormalized: normalized,
    lastNicknameChangeAt: Number.isFinite(changedMillis) ? new Date(changedMillis).toISOString() : null,
    nicknameChangeRemainingMs: availableAt === null ? 0 : Math.max(0, availableAt - now),
    nicknameChangeAvailableAt: availableAt === null ? null : new Date(availableAt).toISOString(),
    progression: viewProgression(document, now)
  };
}

function profileBase(uid, email) {
  return {
    id: uid,
    gmail: email ?? "",
    nombreUsuario: "",
    apodo: "",
    apodoNormalizado: "",
    fechaUltimoCambioApodo: null,
    monedas: 0,
    partidasCompletadas: 0,
    victorias: 0,
    derrotas: 0,
    empates: 0,
    experiencia: 0,
    nivel: 0
  };
}

function updateWrite(name, fields, { updateTime, exists, serverTimestamps = [] } = {}) {
  const write = {
    update: { name, fields: encodeFields(fields) },
    updateMask: { fieldPaths: Object.keys(fields) }
  };
  if (updateTime) write.currentDocument = { updateTime };
  else if (exists !== undefined) write.currentDocument = { exists };
  if (serverTimestamps.length) {
    write.updateTransforms = serverTimestamps.map((fieldPath) => ({
      fieldPath,
      setToServerValue: "REQUEST_TIME"
    }));
  }
  return write;
}

function timestampFrom(value) {
  if (typeof value !== "string") return null;
  const millis = Date.parse(value);
  return Number.isFinite(millis) ? millis : null;
}

async function serviceAccessToken(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    throw new ProfileApiError("PROFILE_BACKEND_NOT_CONFIGURED", 503, "El perfil aún no está configurado en el servidor.");
  }
  let account;
  try {
    account = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);
  } catch {
    throw new ProfileApiError("PROFILE_BACKEND_NOT_CONFIGURED", 503, "La credencial del perfil no tiene un formato válido.");
  }
  if (account.project_id !== env.FIREBASE_PROJECT_ID || !account.client_email || !account.private_key) {
    throw new ProfileApiError("PROFILE_BACKEND_NOT_CONFIGURED", 503, "La credencial configurada no corresponde al proyecto Firebase.");
  }
  const nowSeconds = Math.floor(Date.now() / 1000);
  if (serviceTokenCache?.email === account.client_email && serviceTokenCache.expiry > nowSeconds + 60) {
    return serviceTokenCache.token;
  }

  const key = await importPKCS8(account.private_key, "RS256");
  const assertion = await new SignJWT({ scope: FIRESTORE_SCOPE })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(account.client_email)
    .setAudience(account.token_uri || TOKEN_URL)
    .setIssuedAt(nowSeconds)
    .setExpirationTime(nowSeconds + 3600)
    .sign(key);
  const response = await fetch(account.token_uri || TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  const result = await response.json().catch(() => ({}));
  if (!response.ok || typeof result.access_token !== "string") {
    throw new ProfileApiError("PROFILE_BACKEND_UNAVAILABLE", 503, "No se pudo conectar con Firestore.");
  }
  serviceTokenCache = {
    email: account.client_email,
    token: result.access_token,
    expiry: nowSeconds + Number(result.expires_in || 3600)
  };
  return result.access_token;
}

async function firestoreRequest(env, path, accessToken, body) {
  const response = await fetch(`${FIRESTORE_URL}/${path}`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify(body)
  });
  const text = await response.text();
  let result = {};
  if (text) {
    try { result = JSON.parse(text); } catch { /* batchGet is handled separately */ }
  }
  if (!response.ok) {
    const status = result.error?.status;
    const operation = path.slice(path.lastIndexOf(":") + 1);
    console.error("firestore-rest", operation, response.status, status || "UNKNOWN");
    const transactionConflict = status === "ABORTED" || status === "ALREADY_EXISTS";
    throw new ProfileApiError(
      transactionConflict ? "TRANSACTION_RETRY" : "FIRESTORE_UNAVAILABLE",
      transactionConflict ? 409 : 503,
      "No se pudo guardar el perfil. Inténtalo de nuevo."
    );
  }
  return result;
}

async function beginTransaction(env, token) {
  const result = await firestoreRequest(env, `projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents:beginTransaction`, token, {
    options: { readWrite: {} }
  });
  return result.transaction;
}

async function batchGet(env, token, transaction, names) {
  if (names.length === 0) return new Map();
  const response = await fetch(`${FIRESTORE_URL}/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents:batchGet`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ documents: names, transaction })
  });
  const text = await response.text();
  if (!response.ok) {
    let errorStatus = "UNKNOWN";
    try { errorStatus = JSON.parse(text).error?.status || errorStatus; } catch { /* response may be plain text */ }
    console.error("firestore-rest-batch", response.status, errorStatus);
    throw new ProfileApiError("FIRESTORE_UNAVAILABLE", 503, "No se pudo leer el perfil.");
  }
  const docs = new Map();
  const addResult = (result) => {
    if (result.found?.name) {
      docs.set(result.found.name, result.found);
    } else if (result.missing) {
      docs.set(result.missing, null);
    }
  };
  let parsedBody;
  try { parsedBody = JSON.parse(text.trim()); } catch { /* Firestore may stream one JSON object per line. */ }
  if (Array.isArray(parsedBody)) {
    parsedBody.forEach(addResult);
  } else if (parsedBody && (parsedBody.found || parsedBody.missing)) {
    addResult(parsedBody);
  } else {
    for (const line of text.split(/\r?\n/).filter((value) => value.trim())) {
      let result;
      try { result = JSON.parse(line); } catch { continue; }
      if (Array.isArray(result)) result.forEach(addResult);
      else addResult(result);
    }
  }
  return docs;
}

async function commit(env, token, transaction, writes) {
  if (writes.length === 0) return;
  try {
    await firestoreRequest(env, `projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents:commit`, token, {
      writes,
      transaction
    });
  } catch (error) {
    if (error instanceof ProfileApiError && error.code === "TRANSACTION_RETRY") {
      const targets = writes.map((write) => {
        const name = write.update?.name ?? write.delete ?? "";
        const relative = name.split("/documents/")[1] ?? "";
        const collection = relative.split("/")[0] || "UNKNOWN";
        const action = write.delete ? "delete" : write.currentDocument?.exists === false ? "create" : "update";
        return `${collection}:${action}`;
      });
      console.error("firestore-commit-conflict-targets", targets.join(","));
    }
    throw error;
  }
}

async function rollback(env, token, transaction) {
  try {
    await firestoreRequest(env, `projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents:rollback`, token, { transaction });
  } catch { /* Firestore expires idle transactions automatically. */ }
}

function fieldExists(document, key) {
  return Object.hasOwn(document?.fields ?? {}, key);
}

function applyBaseDefaults(document, uid, email) {
  const base = profileBase(uid, email);
  const patch = {};
  for (const [key, value] of Object.entries(base)) {
    if (!fieldExists(document, key)) patch[key] = value;
  }
  return patch;
}

function reservationOwner(document) {
  return readField(document, "uid");
}

function nicknameError(code) {
  const messages = {
    NICKNAME_TAKEN: "Ese apodo ya está en uso.",
    NICKNAME_MIGRATION_CONFLICT: "No se pudo recuperar tu apodo actual. Contacta con soporte.",
    NICKNAME_COOLDOWN: "Aún no puedes cambiar tu apodo.",
    NICKNAME_RESERVATION_INCONSISTENT: "No se pudo actualizar la reserva. Inténtalo de nuevo."
  };
  return new ProfileApiError(code, code === "NICKNAME_COOLDOWN" ? 423 : 409, messages[code] || "El apodo no es válido.");
}

function profileFromDocument(document, now) {
  return decodeProfile(document, now);
}

const FRIEND_CODE = /^[0-9A-F]{10}$/;
const MAX_FRIENDS = 50;

function friendIds(user) {
  try {
    const ids = JSON.parse(readField(user, "amigos") ?? "[]");
    if (Array.isArray(ids)) return [...new Set(ids.filter(id => typeof id === "string" &&
      /^[a-zA-Z0-9_-]{1,128}$/.test(id)))].slice(0, MAX_FRIENDS);
  } catch { }
  return [];
}

function requestIds(user, field) {
  try {
    const ids = JSON.parse(readField(user, field) ?? "[]");
    return Array.isArray(ids) ? [...new Set(ids.filter(id => typeof id === "string" && /^[a-zA-Z0-9_-]{1,128}$/.test(id)))].slice(0, MAX_FRIENDS) : [];
  } catch { return []; }
}

function friendSummary(id, user) {
  const nick = validateNickname(readField(user, "apodo") ?? "");
  return { id, nickname: nick.ok ? nick.nickname : "Jugador" };
}

async function friendsApi(request, env, uid, token, userName) {
  const transaction = await beginTransaction(env, token);
  try {
    const user = (await batchGet(env, token, transaction, [userName])).get(userName);
    if (!user) throw new ProfileApiError("PROFILE_REQUIRED", 409, "Abre primero tu perfil.");
    const friends = friendIds(user);
    if (request.method === "GET") {
      const incoming = requestIds(user, "solicitudesAmistad");
      const outgoing = requestIds(user, "solicitudesEnviadas");
      const allIds = [...new Set([...friends, ...incoming, ...outgoing])];
      const names = allIds.map(id => docName(env.FIREBASE_PROJECT_ID, "Usuarios", id));
      const others = names.length ? await batchGet(env, token, transaction, names) : new Map();
      const summaries = ids => ids.flatMap(id => {
        const document = others.get(docName(env.FIREBASE_PROJECT_ID, "Usuarios", id));
        return document ? [friendSummary(id, document)] : [];
      });
      let code = readField(user, "codigoAmigo");
      if (!FRIEND_CODE.test(code ?? "")) {
        code = crypto.randomUUID().replaceAll("-", "").slice(0, 10).toUpperCase();
        await commit(env, token, transaction, [
          updateWrite(userName, { codigoAmigo: code }, { updateTime: user.updateTime }),
          updateWrite(docName(env.FIREBASE_PROJECT_ID, "CodigosAmigo", code), { uid }, { exists: false })
        ]);
      } else {
        await rollback(env, token, transaction);
      }
      return { code, friends: summaries(friends), requests: summaries(incoming), sent: summaries(outgoing) };
    }

    const text = await request.text();
    let payload;
    try { payload = text.length <= 160 ? JSON.parse(text) : null; } catch { payload = null; }
    const action = payload?.action ?? "request";
    if (!["request", "accept", "decline"].includes(action)) throw new ProfileApiError("INVALID_FRIEND_ACTION", 400, "Solicitud no válida.");
    if (action !== "request") {
      const otherId = payload?.id;
      if (typeof otherId !== "string" || !/^[a-zA-Z0-9_-]{1,128}$/.test(otherId) || otherId === uid) {
        throw new ProfileApiError("INVALID_FRIEND_ACTION", 400, "Solicitud no válida.");
      }
      const incoming = requestIds(user, "solicitudesAmistad");
      const otherName = docName(env.FIREBASE_PROJECT_ID, "Usuarios", otherId);
      const other = (await batchGet(env, token, transaction, [otherName])).get(otherName);
      if (!other) throw new ProfileApiError("FRIEND_NOT_FOUND", 404, "No encontramos esa cuenta.");
      const already = friends.includes(otherId) && friendIds(other).includes(uid);
      if (!incoming.includes(otherId)) {
        if (already && action === "accept") { await rollback(env, token, transaction); return { ok: true }; }
        throw new ProfileApiError("FRIEND_REQUEST_NOT_FOUND", 409, "La solicitud ya no está disponible.");
      }
      const userFields = { solicitudesAmistad: JSON.stringify(incoming.filter(id => id !== otherId)) };
      const otherFields = { solicitudesEnviadas: JSON.stringify(requestIds(other, "solicitudesEnviadas").filter(id => id !== uid)) };
      if (action === "accept") {
        const theirs = friendIds(other);
        if ((!friends.includes(otherId) && friends.length >= MAX_FRIENDS) || (!theirs.includes(uid) && theirs.length >= MAX_FRIENDS)) {
          throw new ProfileApiError("FRIEND_LIMIT", 409, "Una de las dos listas de amigos está llena.");
        }
        userFields.amigos = JSON.stringify([...new Set([...friends, otherId])]);
        otherFields.amigos = JSON.stringify([...new Set([...theirs, uid])]);
        userFields.solicitudesEnviadas = JSON.stringify(requestIds(user, "solicitudesEnviadas").filter(id => id !== otherId));
        otherFields.solicitudesAmistad = JSON.stringify(requestIds(other, "solicitudesAmistad").filter(id => id !== uid));
      }
      await commit(env, token, transaction, [
        updateWrite(userName, userFields, { updateTime: user.updateTime }),
        updateWrite(otherName, otherFields, { updateTime: other.updateTime })
      ]);
      return { ok: true };
    }
    const code = typeof payload?.code === "string" ? payload.code.trim().toUpperCase() : "";
    if (!FRIEND_CODE.test(code)) throw new ProfileApiError("INVALID_FRIEND_CODE", 400, "Escribe un código de 10 caracteres.");
    const codeName = docName(env.FIREBASE_PROJECT_ID, "CodigosAmigo", code);
    const codeDoc = (await batchGet(env, token, transaction, [codeName])).get(codeName);
    const otherId = readField(codeDoc, "uid");
    if (!/^[a-zA-Z0-9_-]{1,128}$/.test(otherId ?? "")) {
      throw new ProfileApiError("FRIEND_NOT_FOUND", 404, "No encontramos a nadie con ese código.");
    }
    if (uid === otherId) throw new ProfileApiError("FRIEND_SELF", 409, "Ese es tu propio código.");
    const otherName = docName(env.FIREBASE_PROJECT_ID, "Usuarios", otherId);
    const other = (await batchGet(env, token, transaction, [otherName])).get(otherName);
    if (!other) throw new ProfileApiError("FRIEND_NOT_FOUND", 404, "No encontramos a nadie con ese código.");
    const theirs = friendIds(other);
    if (friends.includes(otherId) && theirs.includes(uid)) {
      await rollback(env, token, transaction);
      return { friend: friendSummary(otherId, other), status: "FRIENDS" };
    }
    const sent = requestIds(user, "solicitudesEnviadas");
    const incoming = requestIds(other, "solicitudesAmistad");
    if (sent.includes(otherId) && incoming.includes(uid)) {
      await rollback(env, token, transaction);
      return { friend: friendSummary(otherId, other), status: "PENDING" };
    }
    if (friends.length >= MAX_FRIENDS || theirs.length >= MAX_FRIENDS || sent.length >= MAX_FRIENDS || incoming.length >= MAX_FRIENDS) {
      throw new ProfileApiError("FRIEND_LIMIT", 409, "La lista de amigos o solicitudes está llena.");
    }
    await commit(env, token, transaction, [
      updateWrite(userName, { solicitudesEnviadas: JSON.stringify([...new Set([...sent, otherId])]) }, { updateTime: user.updateTime }),
      updateWrite(otherName, { solicitudesAmistad: JSON.stringify([...new Set([...incoming, uid])]) }, { updateTime: other.updateTime })
    ]);
    return { friend: friendSummary(otherId, other), status: "PENDING" };
  } catch (error) {
    await rollback(env, token, transaction);
    throw error;
  }
}

export async function hasFriend(env, uid, targetUid) {
  const token = await serviceAccessToken(env);
  const name = docName(env.FIREBASE_PROJECT_ID, "Usuarios", uid);
  const user = (await batchGet(env, token, undefined, [name])).get(name);
  return friendIds(user).includes(targetUid);
}

function viewProgression(document, now = Date.now()) {
  return progressionView(nonNegativeCounter(readField(document, "monedas")),
    readCardProgress(readField(document, "progresoCartas")),
    readField(document, "ultimoRegaloDiario"), readField(document, "rachaDiaria"), now);
}

const progressionErrors = {
  DAILY_ALREADY_CLAIMED: "Ya has reclamado el regalo de hoy.",
  CHEST_NOT_ENOUGH_COINS: "No tienes monedas suficientes para abrir el cofre.",
  CARD_NOT_ENOUGH_COPIES: "Todavía no tienes suficientes copias.",
  CARD_MAX_LEVEL: "Esta carta ya está al máximo nivel.",
  UNKNOWN_CARD: "Esta carta no existe."
};

async function updateProgression(request, env, uid, token, userName) {
  const text = await request.text();
  let input;
  try { input = text.length <= 512 ? JSON.parse(text) : null; } catch { input = null; }
  const { action, requestId, card = null, expectedCopies } = input ?? {};
  if (!["daily", "chest", "upgrade"].includes(action) || typeof requestId !== "string" ||
      !/^[0-9a-f-]{36}$/.test(requestId) ||
      (action === "upgrade" ? typeof card !== "string" || card.length > 40 : card !== null)) {
    throw new ProfileApiError("INVALID_PROGRESSION_REQUEST", 400, "La operación no es válida.");
  }
  const receiptName = docName(env.FIREBASE_PROJECT_ID, "OperacionesProgreso", `${uid}_${requestId}`);
  const transaction = await beginTransaction(env, token);
  try {
    const docs = await batchGet(env, token, transaction, [userName, receiptName]);
    const user = docs.get(userName);
    if (!user) throw new ProfileApiError("PROFILE_REQUIRED", 409, "Abre primero tu perfil.");
    const receipt = docs.get(receiptName);
    if (receipt) {
      if (readField(receipt, "accion") !== action || readField(receipt, "carta") !== card) {
        throw new ProfileApiError("PROGRESSION_REQUEST_REUSED", 409, "La operación no coincide con la original.");
      }
      await rollback(env, token, transaction);
      return { progression: viewProgression(user), ...JSON.parse(readField(receipt, "respuesta")) };
    }
    if (action === "upgrade" && expectedCopies === undefined) {
      throw new ProfileApiError("UPGRADE_APP_OUTDATED", 409, "Actualiza FortRush para usar el coste de mejora por nivel.");
    }
    const now = Date.now();
    const tickets = JSON.parse(readField(user, "cofresOffline") ?? "[]");
    const ticketIndex = action === "chest" ? tickets.findIndex(ticket => ticket.requestId === requestId) : -1;
    const ticket = tickets[ticketIndex];
    const ids = [...Object.keys(MATCH_BALANCE.cards.troops), ...Object.keys(MATCH_BALANCE.cards.towers)];
    let draw = 0;
    const next = ticket
      ? applyProgression(viewProgression(user, now), action, card, () => ids.indexOf(ticket.loot[draw++]))
      : applyProgression(viewProgression(user, now), action, card);
    if (next.error) {
      throw new ProfileApiError(next.error, 409, progressionErrors[next.error]);
    }
    if (action === "upgrade" && expectedCopies !== next.upgradeCost) {
      throw new ProfileApiError("UPGRADE_COST_CHANGED", 409, "El coste cambió. Revisa las copias necesarias y vuelve a pulsar Mejorar.");
    }
    const fields = { monedas: next.coins, progresoCartas: JSON.stringify(next.cards) };
    if (ticketIndex >= 0) fields.cofresOffline = JSON.stringify(tickets.filter((_, index) => index !== ticketIndex));
    if (action === "daily") {
      fields.ultimoRegaloDiario = next.lastClaim;
      fields.rachaDiaria = next.streak;
    }
    const response = { loot: next.loot ?? [], earned: next.earned ?? 0, upgraded: next.upgraded ?? null };
    await commit(env, token, transaction, [
      updateWrite(userName, fields, { updateTime: user.updateTime }),
      updateWrite(receiptName, { accion: action, carta: card, respuesta: JSON.stringify(response) },
        { exists: false, serverTimestamps: ["creadoEn"] })
    ]);
    return {
      progression: viewProgression({ fields: { ...user.fields, ...encodeFields(fields) } }, now),
      ...response
    };
  } catch (error) {
    await rollback(env, token, transaction);
    throw error;
  }
}

async function handleProfileApiOnce(request, env, uid, email = "") {
  const url = new URL(request.url);
  const token = await serviceAccessToken(env);
  const userDocumentName = docName(env.FIREBASE_PROJECT_ID, "Usuarios", uid);
  if (url.pathname === "/api/profile/offline-chests" && request.method === "GET") {
    const transaction = await beginTransaction(env, token);
    try {
      const user = (await batchGet(env, token, transaction, [userDocumentName])).get(userDocumentName);
      if (!user) throw new ProfileApiError("PROFILE_REQUIRED", 409, "Abre primero tu perfil.");
      const tickets = JSON.parse(readField(user, "cofresOffline") ?? "[]");
      const view = viewProgression(user);
      const target = Math.min(128, Math.max(8, Math.floor(view.coins / view.chestCost)));
      const previous = tickets.length;
      while (tickets.length < target) {
        const sample = applyProgression({ ...view, coins: view.chestCost }, "chest", null);
        tickets.push({ requestId: crypto.randomUUID(), loot: sample.loot });
      }
      if (tickets.length !== previous) {
        await commit(env, token, transaction, [
          updateWrite(userDocumentName, { cofresOffline: JSON.stringify(tickets) }, { updateTime: user.updateTime })
        ]);
      } else await rollback(env, token, transaction);
      return { tickets };
    } catch (error) {
      await rollback(env, token, transaction);
      throw error;
    }
  }
  if (url.pathname === "/api/profile/friends" && ["GET", "POST"].includes(request.method)) {
    return friendsApi(request, env, uid, token, userDocumentName);
  }
  if (request.method === "POST" && url.pathname === "/api/profile/progression") {
    return updateProgression(request, env, uid, token, userDocumentName);
  }

  if (request.method === "GET" && url.pathname === "/api/profile/me") {
    const transaction = await beginTransaction(env, token);
    try {
      const read = await batchGet(env, token, transaction, [userDocumentName]);
      const userDocument = read.get(userDocumentName) ?? null;
      if (!userDocument) {
        const base = profileBase(uid, email);
        await commit(env, token, transaction, [
          updateWrite(userDocumentName, base, { exists: false, serverTimestamps: ["creadoEn"] })
        ]);
        return profileFromDocument({ fields: encodeFields(base) }, Date.now());
      }

      const patch = applyBaseDefaults(userDocument, uid, email);
      if (!fieldExists(userDocument, "creadoEn")) {
        delete patch.creadoEn;
      }
      const checked = validateNickname(readField(userDocument, "apodo") ?? "");
      let reservationDocument = null;
      let reservationName = null;
      if (checked.ok) {
        reservationName = docName(env.FIREBASE_PROJECT_ID, "Apodos", checked.normalized);
        reservationDocument = (await batchGet(env, token, transaction, [reservationName])).get(reservationName) ?? null;
        if (reservationDocument && reservationOwner(reservationDocument) !== uid) {
          throw nicknameError("NICKNAME_MIGRATION_CONFLICT");
        }
        if (!reservationDocument) {
          const reserveFields = { uid, apodo: checked.nickname };
          const reservedWrite = updateWrite(reservationName, reserveFields, {
            exists: false,
            serverTimestamps: ["reservadoEn"]
          });
          await commit(env, token, transaction, [
            ...(userDocument.updateTime && Object.keys(patch).length ? [updateWrite(userDocumentName, patch, { updateTime: userDocument.updateTime })] : []),
            reservedWrite
          ]);
          return profileFromDocument({ ...userDocument, fields: { ...userDocument.fields, ...encodeFields(patch), apodoNormalizado: encodeField(checked.normalized) } }, Date.now());
        }
        if (readField(userDocument, "apodoNormalizado") !== checked.normalized) patch.apodoNormalizado = checked.normalized;
      }

      if (Object.keys(patch).length) {
        await commit(env, token, transaction, [updateWrite(userDocumentName, patch, { updateTime: userDocument.updateTime })]);
      } else {
        await rollback(env, token, transaction);
      }
      const refreshed = { ...userDocument, fields: { ...userDocument.fields, ...encodeFields(patch) } };
      if (checked.ok) refreshed.fields.apodoNormalizado = encodeField(checked.normalized);
      return profileFromDocument(refreshed, Date.now());
    } catch (error) {
      await rollback(env, token, transaction);
      throw error;
    }
  }

  if (request.method === "GET" && url.pathname === "/api/nicknames/availability") {
    const checked = validateNickname(url.searchParams.get("nickname"));
    if (!checked.ok) {
      throw new ProfileApiError(checked.code, 400, getNicknamePolicyMessage(checked.code) || "El apodo no es válido.");
    }
    const transaction = await beginTransaction(env, token);
    try {
      const reservationName = docName(env.FIREBASE_PROJECT_ID, "Apodos", checked.normalized);
      const document = (await batchGet(env, token, transaction, [reservationName])).get(reservationName) ?? null;
      await rollback(env, token, transaction);
      return { available: !document || reservationOwner(document) === uid };
    } catch (error) {
      await rollback(env, token, transaction);
      throw error;
    }
  }

  if (request.method === "PUT" && url.pathname === "/api/profile/nickname") {
    let body;
    try { body = await request.json(); } catch { throw new ProfileApiError("INVALID_JSON", 400, "La solicitud no tiene un formato válido."); }
    const checked = validateNickname(body?.nickname);
    if (!checked.ok) {
      throw new ProfileApiError(checked.code, 400, getNicknamePolicyMessage(checked.code) || "El apodo no es válido.");
    }

    const transaction = await beginTransaction(env, token);
    try {
      const userRead = await batchGet(env, token, transaction, [userDocumentName]);
      const userDocument = userRead.get(userDocumentName) ?? null;
      const existingFields = userDocument?.fields ?? {};
      const oldRawNickname = readField(userDocument, "apodo") ?? "";
      const oldCheck = validateNickname(oldRawNickname);
      const oldNormalized = oldCheck.ok ? oldCheck.normalized : null;
      const lastChangedAt = timestampFrom(readField(userDocument, "fechaUltimoCambioApodo"));
      const targetName = docName(env.FIREBASE_PROJECT_ID, "Apodos", checked.normalized);
      const oldName = oldNormalized ? docName(env.FIREBASE_PROJECT_ID, "Apodos", oldNormalized) : null;
      const names = [...new Set([targetName, ...(oldName && oldName !== targetName ? [oldName] : [])])];
      const reservations = await batchGet(env, token, transaction, names);
      const targetReservation = reservations.get(targetName) ?? null;
      const oldReservation = oldName && oldName !== targetName ? (reservations.get(oldName) ?? null) : null;

      if (targetReservation && reservationOwner(targetReservation) !== uid) throw nicknameError("NICKNAME_TAKEN");

      if (oldNormalized === checked.normalized) {
        const patch = {};
        if (!userDocument) Object.assign(patch, profileBase(uid, email));
        if (oldRawNickname !== oldCheck.nickname) patch.apodo = oldCheck.nickname;
        if (readField(userDocument, "apodoNormalizado") !== checked.normalized) patch.apodoNormalizado = checked.normalized;
        const writes = [];
        if (!targetReservation) writes.push(updateWrite(targetName, { uid, apodo: oldCheck.nickname }, { exists: false, serverTimestamps: ["reservadoEn"] }));
        if (Object.keys(patch).length) writes.push(updateWrite(userDocumentName, patch, { ...(userDocument ? { updateTime: userDocument.updateTime } : { exists: false }) }));
        await commit(env, token, transaction, writes);
        if (!writes.length) await rollback(env, token, transaction);
        const current = { ...(userDocument ?? {}), fields: { ...(userDocument?.fields ?? {}), ...encodeFields(patch) } };
        return profileFromDocument(current, Date.now());
      }

      const initialRegistration = oldNormalized === null && lastChangedAt === null;
      const now = Date.now();
      if (!initialRegistration && lastChangedAt !== null) {
        const availableAt = lastChangedAt + COOLDOWN_MS;
        if (now < availableAt) {
          throw new ProfileApiError("NICKNAME_COOLDOWN", 423, "Aún no puedes cambiar tu apodo.", {
            remainingMs: availableAt - now,
            availableAt: new Date(availableAt).toISOString()
          });
        }
      }
      if (oldReservation && reservationOwner(oldReservation) !== uid) throw nicknameError("NICKNAME_RESERVATION_INCONSISTENT");

      const patch = {
        ...(!userDocument ? profileBase(uid, email) : {}),
        id: uid,
        gmail: readField(userDocument, "gmail") ?? email ?? "",
        nombreUsuario: readField(userDocument, "nombreUsuario") ?? "",
        apodo: checked.nickname,
        apodoNormalizado: checked.normalized,
        fechaUltimoCambioApodo: initialRegistration ? null : null,
        monedas: readField(userDocument, "monedas") ?? 0,
        experiencia: readField(userDocument, "experiencia") ?? 0,
        nivel: readField(userDocument, "nivel") ?? 0
      };
      const writes = [
        updateWrite(targetName, { uid, apodo: checked.nickname }, {
          ...(targetReservation ? { updateTime: targetReservation.updateTime } : { exists: false }),
          serverTimestamps: ["reservadoEn"]
        }),
        updateWrite(userDocumentName, patch, {
          ...(userDocument ? { updateTime: userDocument.updateTime } : { exists: false }),
          serverTimestamps: initialRegistration ? [] : ["fechaUltimoCambioApodo"]
        })
      ];
      if (oldReservation && oldName && oldName !== targetName) writes.push({ delete: oldName });
      await commit(env, token, transaction, writes);

      const responseDocument = {
        fields: {
          ...existingFields,
          ...encodeFields(patch),
          ...(initialRegistration ? {} : { fechaUltimoCambioApodo: encodeField(new Date(now).toISOString()) })
        }
      };
      return decodeProfile(responseDocument, now);
    } catch (error) {
      await rollback(env, token, transaction);
      throw error;
    }
  }

  throw new ProfileApiError("NOT_FOUND", 404, "Ruta no encontrada.");
}

export async function handleProfileApi(request, env, uid, email = "") {
  const maxAttempts = 3;
  const operation = request.method === "POST" && ["/api/profile/progression", "/api/profile/friends"].includes(new URL(request.url).pathname)
    ? await request.text() : null;
  for (let attempt = 0; ; attempt += 1) {
    try {
      const current = operation === null ? request : new Request(request.url, { method: "POST", body: operation });
      return await handleProfileApiOnce(current, env, uid, email);
    } catch (error) {
      if (!(error instanceof ProfileApiError) || error.code !== "TRANSACTION_RETRY" || attempt + 1 >= maxAttempts) {
        throw error;
      }
      await new Promise((resolve) => setTimeout(resolve, 30 * (attempt + 1)));
    }
  }
}

const PROFILE_MATCH_REWARD = Object.freeze({ victory: 250, draw: 100, defeat: 0 });

function nonNegativeCounter(value) {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? Math.max(0, Math.floor(parsed)) : 0;
}

function matchRewardLedgerName(env, matchId) {
  if (typeof matchId !== "string" || !/^[A-Za-z0-9_-]{1,80}$/.test(matchId)) {
    throw new ProfileApiError("INVALID_MATCH_ID", 400, "El resultado de partida no es válido.");
  }
  return docName(env.FIREBASE_PROJECT_ID, "ResultadosPartida", matchId);
}

function readExistingMatchSettlement(document, players) {
  if (readField(document, "jugador1Uid") !== players[0].uid ||
      readField(document, "jugador2Uid") !== players[1].uid) {
    throw new ProfileApiError("MATCH_RESULT_CONFLICT", 409, "El resultado de esta partida ya está registrado.");
  }
  return {
    status: "SETTLED",
    awardsByUid: {
      [players[0].uid]: nonNegativeCounter(readField(document, "jugador1Recompensa")),
      [players[1].uid]: nonNegativeCounter(readField(document, "jugador2Recompensa"))
    },
    balancesByUid: {
      [players[0].uid]: nonNegativeCounter(readField(document, "jugador1Saldo")),
      [players[1].uid]: nonNegativeCounter(readField(document, "jugador2Saldo"))
    }
  };
}

/**
 * Reads public in-game names from profiles using the server credential. Names
 * supplied by Android are intentionally not accepted as authoritative here.
 */
export async function loadMatchProfiles(env, uids) {
  const uniqueUids = [...new Set(uids.filter((uid) => typeof uid === "string" && uid.length > 0))];
  const token = await serviceAccessToken(env);
  const transaction = await beginTransaction(env, token);
  try {
    const names = uniqueUids.map((uid) => docName(env.FIREBASE_PROJECT_ID, "Usuarios", uid));
    const documents = await batchGet(env, token, transaction, names);
    const result = Object.fromEntries(uniqueUids.map((uid, index) => {
      const document = documents.get(names[index]);
      const nickname = validateNickname(readField(document, "apodo") ?? "");
      const cardLevels = Object.fromEntries(
        Object.entries(readCardProgress(readField(document, "progresoCartas")))
          .map(([id, card]) => [id, card.level])
      );
      return [uid, { nickname: nickname.ok ? nickname.nickname : "Jugador", cardLevels }];
    }));
    await rollback(env, token, transaction);
    return result;
  } catch (error) {
    await rollback(env, token, transaction);
    throw error;
  }
}

async function settleMatchProfilesOnce(env, match) {
  const players = [...(match?.players ?? [])].sort((a, b) => a.playerNumber - b.playerNumber);
  const result = match?.game?.result;
  if (players.length !== 2 || players.some((player, index) => player.playerNumber !== index + 1 || !player.uid) ||
      players[0].uid === players[1].uid || !result ||
      (result.winnerPlayerNumber !== null && ![1, 2].includes(result.winnerPlayerNumber))) {
    throw new ProfileApiError("INVALID_MATCH_RESULT", 400, "No se pudo guardar el resultado de la partida.");
  }

  const token = await serviceAccessToken(env);
  const transaction = await beginTransaction(env, token);
  const ledgerName = matchRewardLedgerName(env, match.matchId);
  const userNames = players.map((player) => docName(env.FIREBASE_PROJECT_ID, "Usuarios", player.uid));
  try {
    const documents = await batchGet(env, token, transaction, [ledgerName, ...userNames]);
    const existingLedger = documents.get(ledgerName);
    if (existingLedger) {
      const settlement = readExistingMatchSettlement(existingLedger, players);
      await rollback(env, token, transaction);
      return settlement;
    }

    const rewards = players.map((player) => result.winnerPlayerNumber === null
      ? PROFILE_MATCH_REWARD.draw
      : result.winnerPlayerNumber === player.playerNumber
        ? PROFILE_MATCH_REWARD.victory
        : PROFILE_MATCH_REWARD.defeat);
    const balances = [];
    const writes = [];
    for (let index = 0; index < players.length; index += 1) {
      const player = players[index];
      const userDocument = documents.get(userNames[index]) ?? null;
      const fields = {
        ...(!userDocument ? profileBase(player.uid, "") : {}),
        monedas: nonNegativeCounter(readField(userDocument, "monedas")) + rewards[index],
        partidasCompletadas: nonNegativeCounter(readField(userDocument, "partidasCompletadas")) + 1,
        victorias: nonNegativeCounter(readField(userDocument, "victorias")) + Number(result.winnerPlayerNumber === player.playerNumber),
        derrotas: nonNegativeCounter(readField(userDocument, "derrotas")) + Number(result.winnerPlayerNumber !== null && result.winnerPlayerNumber !== player.playerNumber),
        empates: nonNegativeCounter(readField(userDocument, "empates")) + Number(result.winnerPlayerNumber === null)
      };
      balances.push(fields.monedas);
      writes.push(updateWrite(userNames[index], fields, userDocument
        ? { updateTime: userDocument.updateTime }
        : { exists: false, serverTimestamps: ["creadoEn"] }));
    }

    writes.push(updateWrite(ledgerName, {
      matchId: match.matchId,
      jugador1Uid: players[0].uid,
      jugador2Uid: players[1].uid,
      ganadorNumero: result.winnerPlayerNumber,
      motivo: result.reason,
      duracionMs: result.elapsedMatchMs,
      jugador1Recompensa: rewards[0],
      jugador2Recompensa: rewards[1],
      jugador1Saldo: balances[0],
      jugador2Saldo: balances[1]
    }, { exists: false, serverTimestamps: ["creadoEn"] }));
    await commit(env, token, transaction, writes);
    return {
      status: "SETTLED",
      awardsByUid: { [players[0].uid]: rewards[0], [players[1].uid]: rewards[1] },
      balancesByUid: { [players[0].uid]: balances[0], [players[1].uid]: balances[1] }
    };
  } catch (error) {
    await rollback(env, token, transaction);
    throw error;
  }
}

/**
 * Atomically updates both profiles and creates a per-match ledger document.
 * The ledger makes retries safe if the Worker is interrupted after Firestore
 * commits but before the Durable Object stores its settlement state.
 */
export async function settleMatchProfiles(env, match) {
  for (let attempt = 0; ; attempt += 1) {
    try {
      return await settleMatchProfilesOnce(env, match);
    } catch (error) {
      if (!(error instanceof ProfileApiError) || error.code !== "TRANSACTION_RETRY" || attempt >= 2) throw error;
      await new Promise((resolve) => setTimeout(resolve, 30 * (attempt + 1)));
    }
  }
}


/** Local winners/coins are never accepted as account writes: replay the original engine. */
export async function settleSoloProfile(env, uid, proof) {
  const token = await serviceAccessToken(env);
  if (!proof || typeof proof.matchId !== "string" || !/^[a-zA-Z0-9-]{1,80}$/.test(proof.matchId)) {
    throw new ProfileApiError("INVALID_SOLO_REPLAY", 400, "No se pudo verificar esta partida solitaria.");
  }
  const fingerprint = [...new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(JSON.stringify(proof))))]
    .map(byte => byte.toString(16).padStart(2, "0")).join("");
  for (let attempt = 0; ; attempt++) {
    const transaction = await beginTransaction(env, token);
    try {
      const userName = docName(env.FIREBASE_PROJECT_ID, "Usuarios", uid);
      const ledgerName = docName(env.FIREBASE_PROJECT_ID, "ResultadosSolitario", uid + "_" + proof.matchId);
      const documents = await batchGet(env, token, transaction, [userName, ledgerName]);
      const user = documents.get(userName);
      if (!user) throw new ProfileApiError("PROFILE_REQUIRED", 409, "Carga primero tu perfil.");
      const ledger = documents.get(ledgerName);
      if (ledger) {
        if (readField(ledger, "huella") !== fingerprint) throw new ProfileApiError("SOLO_RESULT_CONFLICT", 409, "Esta partida ya tiene otro registro.");
        await rollback(env, token, transaction);
        return { coinsAwarded: readField(ledger, "monedas"), progression: viewProgression(user) };
      }
      const levels = Object.fromEntries(Object.entries(readCardProgress(readField(user, "progresoCartas"))).map(([id, card]) => [id, card.level]));
      let result;
      try { result = verifySoloReplay(proof, levels); }
      catch { throw new ProfileApiError("INVALID_SOLO_REPLAY", 400, "No se pudo verificar esta partida solitaria."); }
      const award = result.winnerPlayerNumber === null ? PROFILE_MATCH_REWARD.draw
        : result.winnerPlayerNumber === 1 ? PROFILE_MATCH_REWARD.victory : PROFILE_MATCH_REWARD.defeat;
      const coins = nonNegativeCounter(readField(user, "monedas")) + award;
      await commit(env, token, transaction, [
        updateWrite(userName, { monedas: coins }, { updateTime: user.updateTime }),
        updateWrite(ledgerName, { usuario: uid, huella: fingerprint, monedas: award,
          ganador: result.winnerPlayerNumber, duracionMs: result.elapsedMatchMs, version: proof.balanceVersion },
          { exists: false, serverTimestamps: ["creadoEn"] })
      ]);
      const updated = structuredClone(user);
      updated.fields.monedas = encodeField(coins);
      return { coinsAwarded: award, progression: viewProgression(updated) };
    } catch (error) {
      await rollback(env, token, transaction);
      if (error instanceof ProfileApiError && error.code === "TRANSACTION_RETRY" && attempt < 2) continue;
      throw error;
    }
  }
}
