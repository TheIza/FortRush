import assert from 'node:assert/strict';
// Run after pressing Jugar on Android and forwarding TCP 38472 to 38471 with adb.
let matchId, token, map, state, frames = 0, deltas = 0;
const url = 'ws://127.0.0.1:38472/lan';
let socket;
const seen = new Set();
const guest = 'ffffffff-ffff-4fff-bfff-ffffffffffff';
const timeout = setTimeout(() => { console.error('Timed out', { frames, deltas, seen: [...seen] }); process.exit(1) }, 55000);
function send(type, extra) { socket.send(JSON.stringify({ type, matchId, ...extra })) }
function act(kind, actionId, extra) { send('battle.action',{ kind, actionId, ...extra }) }
const countdown = [];
let rejoining = false;
let resumed = false;
let resumeSequence = -1;
let elapsedBeforeDisconnect = 0;
let testedResync = false;
let sentSurrender = false;
let sawTower = false;
let sawTroops = false;
let retryCount = 0;
let finalState;
function handle(message) {
  const m = JSON.parse(message.data);
  switch(m.type) {
    case 'reserve.rejected': throw new Error(m.reason);
    case 'reserve.accepted': matchId = m.matchId; send('reserve.confirm', {}); break;
    case 'battle.prepare':
      map = m.map; token = m.token;
      assert.ok([8, 10].includes(map.slots.length));
      assert.equal(m.balance.economy.startingCoins,150);
      assert.equal(m.balance.match.durationMs,240000);
      console.log('map, balance and resume token received');
      send('battle.loaded',{}); break;
    case 'match.countdown': countdown.push(m.seconds); break;
    case 'battle.receipt':
      assert.equal(m.ok,true, JSON.stringify(m));
      seen.add(m.actionId);
      break;
    case 'battle.resync':
      assert.ok(m.state);
      resumeSequence = m.state.sequence;
      assert.ok(m.state.elapsedMatchMs >= elapsedBeforeDisconnect + 900, "Host clock advanced while guest was away");
      send('battle.resynced',{sequence:resumeSequence});
      resumed = true;
      console.log('resume on full snapshot sequence',resumeSequence);
      break;
    case 'battle.state': {
      frames++;
      if (m.state) state=m.state;
      else {
        assert.equal(m.baseSequence, state.sequence);
        assert.equal(m.changes.sequence, state.sequence + 1);
        state = {...state, sequence: m.changes.sequence, elapsedMatchMs:m.changes.elapsedMatchMs ?? state.elapsedMatchMs};
        if(m.changes.towers?.upsert?.length) sawTower=true;
        const scouts = m.changes.troops?.upsert?.find(troop => troop.ownerPlayerNumber === 2 && troop.card === "exploradores");
        if (scouts) {
          assert.equal(scouts.maxHealth, 41);
          sawTroops = true;
        }
        deltas++;
      }
      if (state.towers?.length) sawTower = true;
      const scouts = state.troops?.find(troop => troop.ownerPlayerNumber === 2 && troop.card === "exploradores");
      if (scouts) {
        assert.equal(scouts.maxHealth, 41);
        sawTroops = true;
      }
      if (frames===1) {
        assert.deepEqual(countdown,[3,2,1]);
        assert.equal(state.viewerPlayerNumber,2);
        const slotId = map.slots.find(s=>s.owner==='player2').id;
        act('build','tower',{card:'frost_tower',slotId});
        act('build','tower',{card:'frost_tower',slotId});
        act('deploy','deploy',{card:'exploradores',position:map.path.totalLength*0.72});
      }
      if (frames===12 && !rejoining) {
        assert.ok(seen.has('tower') && seen.has('deploy'));
        assert.ok(sawTower && sawTroops);
        assert.equal(m.economy.coinsSpent,145);
        elapsedBeforeDisconnect = state.elapsedMatchMs;
        rejoining=true;
        socket.close();
        setTimeout(connect,1200);
      }
      if (resumed && frames>20 && !testedResync) {
        testedResync=true;
        send('battle.snapshot.request',{});
      }
      if (frames>123 && !sentSurrender) {
        sentSurrender=true;
        act('surrender','surrender',{});
      }
      if (state.result) {
        assert.equal(state.result.reason,'SURRENDER');
        assert.equal(state.result.winnerPlayerNumber,1);
        assert.ok(resumed && deltas>80 && testedResync);
        console.log('victory verified', {frames, deltas, actions:[...seen]});
        finalState = state;
        socket.close();
      }
      break;
    }
  }
}
function connect() {
  socket=new WebSocket(url);
  socket.onopen=()=>rejoining
    ? send('battle.resume',{token})
    : send('reserve',{playerId:guest,accountKey:'f'.repeat(64),nickname:'Invitado LAN',protocolVersion:5,appVersion:'1.0-campo-entrenamiento-1',deck:['exploradores','espadachin','frost_tower','ballista_tower'],cardLevels:{exploradores:2}});
  socket.onmessage=handle;
  socket.onerror=()=>console.error('socket error');
  socket.onclose=()=>{
    if (finalState) {
      const recovery = new WebSocket(url);
      recovery.onopen = () => recovery.send(JSON.stringify({type:'battle.result.request',matchId,token}));
      recovery.onmessage = ({data}) => {
        const reply = JSON.parse(data);
        assert.equal(reply.type,'battle.result.response');
        assert.deepEqual(reply.state.result,finalState.result);
        console.log('terminal snapshot recovered from host storage');
        clearTimeout(timeout);
        recovery.close();
      };
    } else if (rejoining && !resumed && retryCount++ > 0 && retryCount < 5) setTimeout(connect,650);
  };
}
connect();
