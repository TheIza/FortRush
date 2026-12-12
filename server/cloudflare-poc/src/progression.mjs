import { MATCH_BALANCE, MAX_CARD_LEVEL } from "./match-balance.mjs";

export const DAILY_REWARDS = Object.freeze([100, 150, 200, 250, 300, 350, 400]);
export const CHEST_COST = 150;
export const CHEST_SIZE = 5;
export const UPGRADE_COSTS = Object.freeze([5, 10, 15, 20]);
const DAY_MS = 86_400_000;
const cardIds = [...Object.keys(MATCH_BALANCE.cards.troops), ...Object.keys(MATCH_BALANCE.cards.towers)];

export function readCardProgress(serialized) {
  let items;
  try { items = JSON.parse(serialized ?? "{}"); } catch { items = {}; }
  return Object.fromEntries(cardIds.flatMap(id => {
    const item = items?.[id];
    if (!item || !Number.isSafeInteger(item.copies) || item.copies < 0 ||
        !Number.isInteger(item.level) || item.level < 1 || item.level > MAX_CARD_LEVEL) return [];
    return [[id, { copies: item.copies, level: item.level }]];
  }));
}

export function progressionView(coins, cards, lastClaim, streak, now = Date.now()) {
  const date = new Date(now).toISOString().slice(0, 10);
  const yesterday = new Date(now - DAY_MS).toISOString().slice(0, 10);
  const cycle = Number.isInteger(streak) && streak >= 1 && streak <= DAILY_REWARDS.length ? streak : 0;
  const available = lastClaim !== date;
  const day = !available ? (cycle || 1) : lastClaim === yesterday ? cycle % DAILY_REWARDS.length + 1 : 1;
  return {
    coins, cards, chestCost: CHEST_COST, chestSize: CHEST_SIZE,
    upgradeCosts: UPGRADE_COSTS,
    upgradeCopies: UPGRADE_COSTS.at(-1), // Legacy clients can still read the profile.
    maxLevel: MAX_CARD_LEVEL, daily: { date, day, available, rewards: DAILY_REWARDS }
  };
}

function randomIndex(max) {
  const number = new Uint32Array(1);
  const bound = 0x100000000 - (0x100000000 % max);
  do { crypto.getRandomValues(number); } while (number[0] >= bound);
  return number[0] % max;
}

export function applyProgression(view, action, card, random = randomIndex) {
  const cards = structuredClone(view.cards);
  if (action === "daily") {
    if (!view.daily.available) return { error: "DAILY_ALREADY_CLAIMED" };
    const earned = view.daily.rewards[view.daily.day - 1];
    return { coins: view.coins + earned, cards, earned, lastClaim: view.daily.date, streak: view.daily.day };
  }
  if (action === "chest") {
    if (view.coins < CHEST_COST) return { error: "CHEST_NOT_ENOUGH_COINS" };
    const loot = Array.from({ length: CHEST_SIZE }, () => cardIds[random(cardIds.length)]);
    for (const id of loot) {
      const current = cards[id] ?? { level: 1, copies: 0 };
      cards[id] = { ...current, copies: current.copies + 1 };
    }
    return { coins: view.coins - CHEST_COST, cards, loot };
  }
  if (action !== "upgrade" || !cardIds.includes(card)) return { error: "UNKNOWN_CARD" };
  const current = cards[card] ?? { level: 1, copies: 0 };
  if (current.level >= MAX_CARD_LEVEL) return { error: "CARD_MAX_LEVEL" };
  const cost = UPGRADE_COSTS[current.level - 1];
  if (current.copies < cost) return { error: "CARD_NOT_ENOUGH_COPIES" };
  cards[card] = { level: current.level + 1, copies: current.copies - cost };
  return { coins: view.coins, cards, upgraded: card, upgradeCost: cost };
}
