import assert from "node:assert/strict";
import test from "node:test";
import { verifySoloReplay } from "./src/solo-replay.mjs";
import { makeSoloProof } from "./test-support/solo-fixture.mjs";

test("full solo victory is reconstructed from actions, not a client winner or coin amount", () => {
  const { proof, result } = makeSoloProof();
  const replay = verifySoloReplay({ ...proof, winner: 2, coins: 999999 }, proof.levels);
  assert.equal(result.winnerPlayerNumber, 1);
  assert.deepEqual(replay, result);
});

test("surrender is a verified defeat and an incomplete recording is not rewardable", () => {
  const { proof } = makeSoloProof(true);
  assert.equal(verifySoloReplay(proof, proof.levels).winnerPlayerNumber, 2);
  assert.throws(() => verifySoloReplay({ ...proof, commands: proof.commands.slice(0, -1) }, proof.levels));
});

test("removing the bot or inventing levels cannot forge a solo reward", () => {
  const { proof } = makeSoloProof();
  assert.throws(() => verifySoloReplay(proof, {}));
  const withoutBot = proof.commands.filter(item => item.playerNumber !== 2);
  assert.throws(() => verifySoloReplay({ ...proof, commands: withoutBot }, proof.levels));
  const forged = structuredClone(proof);
  forged.commands.find(item => item.playerNumber === 2).action.kind = "surrender";
  assert.throws(() => verifySoloReplay(forged, proof.levels));
});
