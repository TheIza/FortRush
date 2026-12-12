const freezeRecursively = (value) => {
  if (value && typeof value === "object" && !Object.isFrozen(value)) {
    Object.values(value).forEach(freezeRecursively);
    Object.freeze(value);
  }
  return value;
};

// Bump this version whenever a match-affecting value changes. Matches keep a
// copy so later deployments cannot silently alter an already-started game.
export const MATCH_BALANCE = freezeRecursively({
  version: "fort-rush-2026-12-01.2",
  match: {
    durationMs: 240_000,
    suddenDeathDurationMs: 3_000,
    maxLivingTroopsPerPlayer: 20
  },
  combat: {
    simulationStepMs: 100,
    contactDistance: 40,
    formationSpacing: 24
  },
  economy: {
    startingCoins: 150,
    maximumCoins: 1_000,
    incomeBands: [
      { fromElapsedMs: 0, untilElapsedMs: 180_000, coinsPerSecond: 5 },
      { fromElapsedMs: 180_000, untilElapsedMs: 240_000, coinsPerSecond: 10 }
    ],
    wallBreakReward: { attacker: 50, defender: 30 }
  },
  cards: {
    troops: {
      espadachin: {
        cost: 45,
        unitsPerDeployment: 3,
        health: 60,
        attackDamage: 10,
        attackIntervalMs: 1_000,
        pathTravelMs: 25_000,
        cooldownMs: 3_000
      },
      ariete: {
        cost: 75, unitsPerDeployment: 1, health: 180, attackDamage: 2,
        wallDamage: 34, castleDamage: 24, attackIntervalMs: 1_200, pathTravelMs: 32_000, cooldownMs: 6_000
      },
      exploradores: {
        cost: 40, unitsPerDeployment: 2, health: 38, attackDamage: 7,
        attackIntervalMs: 750, pathTravelMs: 16_000, cooldownMs: 3_000
      },
      escudero: {
        cost: 55,
        unitsPerDeployment: 2,
        health: 110,
        attackDamage: 6,
        attackIntervalMs: 1_000,
        pathTravelMs: 30_000,
        cooldownMs: 3_000,
        damageReduction: {
          againstArrow: { chance: 1, multiplier: 0.70 },
          againstSword: { chance: 0.03, multiplier: 0.70 },
          againstCannon: { chance: 0, multiplier: 1 }
        }
      }
    },
    towers: {
      arrow_tower: {
        cost: 100,
        damage: 8,
        attackIntervalMs: 700,
        projectileSpeed: 800,
        constructionCooldownMs: 0,
        rangeAsBoardWidth: 0.25
      },
      frost_tower: {
        cost: 105, damage: 3, attackIntervalMs: 1_000, projectileSpeed: 750,
        constructionCooldownMs: 0, rangeAsBoardWidth: 0.20, slowMultiplier: 0.65, slowDurationMs: 1_200
      },
      ballista_tower: {
        cost: 135, damage: 34, attackIntervalMs: 2_500, projectileSpeed: 950,
        constructionCooldownMs: 0, rangeAsBoardWidth: 0.23, ramDamageMultiplier: 1.5
      },
      cannon_tower: {
        cost: 130,
        damage: 20,
        attackIntervalMs: 2_000,
        projectileSpeed: 1_300,
        constructionCooldownMs: 0,
        rangeAsBoardWidth: 0.20,
        explosionRadiusAsOwnRange: 0.10
      }
    }
  },
  structures: {
    wallHealth: 250,
    castleHealth: 200
  }
});

export const DEFAULT_MATCH_DECK = Object.freeze(["espadachin", "escudero", "arrow_tower", "cannon_tower"]);
export const MAX_CARD_LEVEL = 5;

export function normalizeCardLevels(input, deck = [...Object.keys(MATCH_BALANCE.cards.troops), ...Object.keys(MATCH_BALANCE.cards.towers)]) {
  if (!input || typeof input !== "object" || Array.isArray(input)) return {};
  return Object.fromEntries(deck.flatMap(id => {
    const level = input[id];
    return Number.isInteger(level) && level > 1 && level <= MAX_CARD_LEVEL ? [[id, level]] : [];
  }));
}

export function levelStat(base, level) {
  return base + Math.max(1, Math.floor(base / 10)) * (level - 1);
}

export function isValidMatchDeck(deck, cards = MATCH_BALANCE.cards) {
  return Array.isArray(deck) && deck.length === 4 && new Set(deck).size === 4 &&
    deck.every(id => typeof id === "string" && (Object.hasOwn(cards.troops, id) || Object.hasOwn(cards.towers, id))) &&
    deck.some(id => Object.hasOwn(cards.troops, id)) && deck.some(id => Object.hasOwn(cards.towers, id));
}

export function cloneMatchBalance() {
  return structuredClone(MATCH_BALANCE);
}

export function incomeEarnedThroughSecond(elapsedSecond, economy = MATCH_BALANCE.economy) {
  const second = Math.max(0, Math.floor(elapsedSecond));
  return economy.incomeBands.reduce((total, band) => {
    const fromSecond = Math.floor(band.fromElapsedMs / 1_000);
    const untilSecond = Math.floor(band.untilElapsedMs / 1_000);
    return total + Math.max(0, Math.min(second, untilSecond) - fromSecond) * band.coinsPerSecond;
  }, 0);
}

export function incomeRateAtElapsedMs(elapsedMs, economy = MATCH_BALANCE.economy) {
  const elapsed = Math.max(0, elapsedMs);
  return economy.incomeBands.find((band) =>
    elapsed >= band.fromElapsedMs && elapsed < band.untilElapsedMs
  )?.coinsPerSecond ?? 0;
}

export function accruePassiveCoins(currentCoins, lastAppliedSecond, elapsedSecond, economy = MATCH_BALANCE.economy) {
  const from = Math.max(0, Math.floor(lastAppliedSecond));
  const through = Math.max(from, Math.floor(elapsedSecond));
  const newIncome = incomeEarnedThroughSecond(through, economy) - incomeEarnedThroughSecond(from, economy);
  const balance = Math.max(0, currentCoins);
  if (balance >= economy.maximumCoins) return balance;
  return Math.min(economy.maximumCoins, balance + newIncome);
}
