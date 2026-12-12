import { createSharedMap } from "../../server/cloudflare-poc/src/shared-map.mjs";
import { cloneMatchBalance } from "../../server/cloudflare-poc/src/match-balance.mjs";
import { initializeCombatState, advanceCombat, deployTroops } from "../../server/cloudflare-poc/src/match-engine.mjs";


// Replica la proyección de la puerta para cargar los módulos originales desde Node.
function gateStation(path, gate) {
  let nearest = Infinity, station = 0;
  for (let i=1; i<path.points.length; i++) {
    const a=path.points[i-1], b=path.points[i], dx=b.x-a.x, dy=b.y-a.y;
    const norm=dx*dx+dy*dy;
    if(!norm) continue;
    const f=Math.max(0,Math.min(1,((gate.x-a.x)*dx+(gate.y-a.y)*dy)/norm));
    const distance=(a.x+f*dx-gate.x)**2+(a.y+f*dy-gate.y)**2;
    if(distance<nearest) { nearest=distance; station=path.cumLen[i-1]+f*(path.cumLen[i]-path.cumLen[i-1]); }
  }
  return station;
}
for (const seed of ["test-seed", "defensa-A", "defensa-B"]) {
  for (const count of [0, 3, 7]) {
    const map = createSharedMap(seed);
    const match = {
      matchId: seed, map, balance: cloneMatchBalance(),
      players: [{ playerNumber: 1 }, { playerNumber: 2 }],
      wallStations: {
        player1: gateStation(map.path, map.wallGates.player1),
        player2: gateStation(map.path, map.wallGates.player2),
      }
    };
    initializeCombatState(match, 0);
    // Designed benchmark: a previously fortified defender, no defending troops.
    match.towers = map.slots.filter(slot => slot.owner === "player2").slice(0, count)
      .map(slot => ({ slotId: slot.id, ownerPlayerNumber: 2, card: "arrow_tower", cost: 100, nextShotAtElapsedMs: 0 }));
    let deployed = 0, aliveAtWall = new Set();
    const approach = match.wallStations.player2 - match.balance.combat.contactDistance;
    for (let time = 0; time <= 120000 && !match.game.result; time += 100) {
      if (time % 9000 === 0) {
        const card = time % 18000 ? "escudero" : "espadachin";
        deployed += deployTroops(match, 1, card, map.path.totalLength * .46, "wave-" + time, time).troopIds?.length ?? 0;
      }
      advanceCombat(match, time);
      for (const troop of match.troops) if (troop.position >= approach - 0.001) aliveAtWall.add(troop.id);
    }
    const { wallHealth, castleHealth } = match.players[1];
    console.log(JSON.stringify({ seed, towers:count, deployed, seenAtWall:aliveAtWall.size, wallHealth, castleHealth }));
  }
}
