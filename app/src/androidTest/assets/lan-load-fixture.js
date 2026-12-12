
  function seedRoster(troopsPerSide, towersPerSide, time) {
    const total = match.map.path.totalLength;
    match.troops = [];
    match.projectiles = [];
    match.towers = [];
    for (const player of match.players) {
      const n = player.playerNumber;
      for (let i = 0; i < troopsPerSide; i++) {
        match.troops.push({
          id: "fixture-" + n + "-" + i, ownerPlayerNumber: n, card: "espadachin",
          position: total * (n === 1 ? .46 : .54) + (i - troopsPerSide / 2) * 2 + (n === 1 ? 1 : -1) * (time % 1700) / 100,
          health: 60, maxHealth: 60, attackDamage: 10, attackIntervalMs: 1000,
          pathTravelMs: 25000, nextAttackAtElapsedMs: time
        });
      }
      const slots = match.map.slots.filter(slot => slot.owner === "player" + n);
      for (let i = 0; i < towersPerSide; i++) {
        const slot = slots[i];
        const card = i % 2 ? "cannon_tower" : "arrow_tower";
        match.towers.push({ slotId: slot.id, ownerPlayerNumber: n, card, nextShotAtElapsedMs: time, cost: 100 });
      }
    }
  }
