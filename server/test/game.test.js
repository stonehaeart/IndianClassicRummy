'use strict';
const assert = require('assert');
const game = require('../game');

let n = 0;
function client(name) {
  n++;
  const pid = `player-${String(n).padStart(4, '0')}-${name}`;
  const c = { pid, name, code: null, last: null, chats: [], errors: [], invites: [], ended: [], online: [] };
  c.send = (o) => {
    if (o.t === 'state') c.last = o;
    else if (o.t === 'chat') c.chats.push(o);
    else if (o.t === 'error') c.errors.push(o.msg);
    else if (o.t === 'invite') c.invites.push(o);
    else if (o.t === 'inviteEnd') c.ended.push(o);
    else if (o.t === 'online') c.online = o.users;
  };
  c.say = (o) => game.handle(c, Object.assign({ pid, name }, o));
  c.lastError = () => c.errors[c.errors.length - 1];
  return c;
}
const card = (suit, rank, copy = 0) => copy * 52 + suit * 13 + (rank - 1);

// First client is the host. Others are invited and accept.
function makeRoom(clients, rounds) {
  clients.forEach((c) => c.say({ t: 'hello' }));
  const host = clients[0];
  for (const c of clients.slice(1)) {
    host.say({ t: 'invite', to: c.pid });
    const inv = c.invites[c.invites.length - 1];
    c.say({ t: 'inviteReply', id: inv.id, accept: true });
  }
  if (rounds) host.say({ t: 'config', rounds });
  return game.rooms.get(host.last.code);
}

// ---- presence: online list and status
const a = client('Asha');
const b = client('Ben');
const d = client('Chitra');
const e = client('Dev');
const f = client('Esha');
a.say({ t: 'hello' });
assert.strictEqual(a.online.length, 0, 'alone');
b.say({ t: 'hello' });
assert.deepStrictEqual(a.online.map((u) => u.name), ['Ben']);
assert.deepStrictEqual(b.online.map((u) => u.name), ['Asha']);
assert.strictEqual(a.online[0].status, 'available');

// ---- cannot join a game by code any more
b.say({ t: 'join', code: 'ABCDE' });
assert.ok(/not found/i.test(b.lastError()));

// ---- invite flow: the host gets a room automatically
d.say({ t: 'hello' });
e.say({ t: 'hello' });
f.say({ t: 'hello' });
b.say({ t: 'invite', to: 'nobody-online' });
assert.ok(/not online/i.test(b.lastError()));
a.say({ t: 'invite', to: b.pid });
assert.strictEqual(a.last.phase, 'lobby');
assert.strictEqual(a.last.host, a.pid);
assert.strictEqual(b.invites.length, 1);
assert.strictEqual(b.invites[0].from, 'Asha');

// decline
const inv1 = b.invites[0];
b.say({ t: 'inviteReply', id: inv1.id, accept: false });
assert.strictEqual(a.last.players.length, 1);
assert.ok(a.chats.some((m) => /declined/i.test(m.text)));
b.say({ t: 'inviteReply', id: inv1.id, accept: true });
assert.strictEqual(b.ended.length, 1, 'old invite is gone');

// accept
a.say({ t: 'invite', to: b.pid });
b.say({ t: 'inviteReply', id: b.invites[1].id, accept: true });
assert.strictEqual(a.last.players.length, 2);
assert.strictEqual(b.last.phase, 'lobby');
assert.strictEqual(game.rooms.size, 1);
// status changes to busy for everybody else
assert.strictEqual(d.online.find((u) => u.name === 'Asha').status, 'busy');
assert.strictEqual(d.online.find((u) => u.name === 'Ben').status, 'busy');
assert.strictEqual(d.online.find((u) => u.name === 'Dev').status, 'available');

// busy players cannot be invited; only the host can invite; guests can't start
d.say({ t: 'invite', to: a.pid });
assert.ok(/already in a game/i.test(d.lastError()));
b.say({ t: 'invite', to: d.pid });
assert.ok(/host/i.test(b.lastError()));
b.say({ t: 'start' });
assert.ok(/host/i.test(b.lastError()));

// config rounds (host only)
b.say({ t: 'config', rounds: 9 });
assert.ok(/host/i.test(b.lastError()));
a.say({ t: 'config', rounds: 2 });
assert.strictEqual(a.last.rounds, 2);

// fill the table (4 max); a fifth invite is refused
a.say({ t: 'invite', to: d.pid });
d.say({ t: 'inviteReply', id: d.invites[0].id, accept: true });
a.say({ t: 'invite', to: e.pid });
e.say({ t: 'inviteReply', id: e.invites[0].id, accept: true });
assert.strictEqual(a.last.players.length, 4);
a.say({ t: 'invite', to: f.pid });
assert.ok(/full/i.test(a.lastError()));

// ---- chat
a.say({ t: 'chat', text: 'hello everyone' });
assert.ok(e.chats.some((m) => m.text === 'hello everyone' && m.name === 'Asha'));

// ---- start, deal, card conservation
a.say({ t: 'start' });
assert.strictEqual(a.last.phase, 'playing');
const room = game.rooms.get(a.last.code);
const total = () => room.players.reduce((s, p) => s + p.hand.length, 0) + room.stock.length + room.discard.length;
assert.strictEqual(total(), 106);
assert.ok(room.players.every((p) => p.hand.length === 13));
assert.ok(!('hands' in a.last));
const all = [a, b, d, e];
const byId = {};
all.forEach((c) => { byId[c.pid] = c; });
const turnClient = () => byId[a.last.turn];

const other = all.find((c) => c.pid !== a.last.turn);
const before = other.errors.length;
other.say({ t: 'draw', from: 'stock' });
assert.ok(other.errors.length > before, 'only the player on turn may draw');

for (let i = 0; i < 12; i++) {
  const c = turnClient();
  c.say({ t: 'draw', from: 'stock' });
  assert.strictEqual(c.last.hand.length, 14);
  c.say({ t: 'discard', card: c.last.hand[13] });
  assert.strictEqual(c.last.hand.length, 13);
  assert.strictEqual(total(), 106);
}
{
  const c = turnClient();
  const top = c.last.discardTop;
  c.say({ t: 'draw', from: 'discard' });
  assert.ok(c.last.hand.includes(top));
  c.say({ t: 'discard', card: c.last.hand[0] });
}

// middle drop = 40
{
  const c = turnClient();
  c.say({ t: 'drop' });
  const me = room.players.find((p) => p.id === c.pid);
  assert.strictEqual(me.status, 'dropped');
  assert.strictEqual(me.roundPts, 40);
}

// invalid declaration = 80 points and out of the deal
room.wild = 9;
{
  const c = turnClient();
  const me = room.players.find((p) => p.id === c.pid);
  me.hand = [card(1, 4), card(1, 5), card(1, 6), card(0, 8), 104, card(0, 10), card(0, 7), card(1, 7), card(2, 7),
    card(3, 2), card(3, 3), card(3, 4), card(3, 5), card(2, 13)];
  room.turnPhase = 'discard';
  c.say({ t: 'declare', groups: [[card(1, 4), card(1, 5), card(1, 6)]], finish: card(2, 13) });
  assert.strictEqual(me.status, 'wrong');
  assert.strictEqual(me.roundPts, 80);
}

// ---- 2 players: first-turn drop = 20, other wins by default, game ends after 1 deal
{
  const p1 = client('Pia');
  const p2 = client('Quin');
  const r2 = makeRoom([p1, p2], 1);
  p1.say({ t: 'start' });
  const first = [p1, p2].find((c) => c.last.turn === c.pid);
  first.say({ t: 'drop' });
  const dropper = r2.players.find((p) => p.id === first.pid);
  assert.strictEqual(dropper.roundPts, 20);
  assert.strictEqual(r2.phase, 'gameEnd');
  const win = r2.results.find((x) => x.status === 'winner');
  assert.strictEqual(win.pts, 0);
  assert.strictEqual(r2.results.find((x) => x.status === 'dropped').pts, 20);
  assert.strictEqual(r2.ranking[0].id, win.id);
  // leaving the finished game makes both available again
  p1.say({ t: 'leave' });
  p2.say({ t: 'leave' });
  assert.strictEqual(game.rooms.has(r2.code), true);
}

// ---- valid declare + show flow
{
  const p1 = client('Rita');
  const p2 = client('Sam');
  const r3 = makeRoom([p1, p2], 2);
  p1.say({ t: 'start' });
  r3.wild = 9;
  const cur = r3.players[r3.turn];
  const oth = r3.players.find((p) => p !== cur);
  const winC = cur.id === p1.pid ? p1 : p2;
  const othC = winC === p1 ? p2 : p1;
  cur.hand = [card(1, 4), card(1, 5), card(1, 6), card(0, 8), 104, card(0, 10), card(0, 7), card(1, 7), card(2, 7),
    card(3, 2), card(3, 3), card(3, 4), card(3, 5), card(2, 13)];
  r3.turnPhase = 'discard';
  const groups = [[card(1, 4), card(1, 5), card(1, 6)], [card(0, 8), 104, card(0, 10)],
    [card(0, 7), card(1, 7), card(2, 7)], [card(3, 2), card(3, 3), card(3, 4), card(3, 5)]];
  winC.say({ t: 'declare', groups, finish: card(2, 13) });
  assert.strictEqual(r3.phase, 'showdown');
  oth.hand = [card(0, 13), card(1, 13), card(2, 12), card(3, 12), card(0, 3), card(1, 3), card(2, 3),
    card(3, 3, 1), card(0, 2), card(1, 2), card(2, 2), card(3, 2, 1), card(0, 5)];
  othC.say({ t: 'show', groups: [[card(0, 3), card(1, 3), card(2, 3)], [card(0, 2), card(1, 2), card(2, 2)]] });
  assert.strictEqual(r3.phase, 'roundEnd');
  assert.strictEqual(r3.results.find((x) => x.status === 'shown').pts, 65);
  assert.strictEqual(r3.results.find((x) => x.status === 'winner').pts, 0);
  winC.say({ t: 'next' });
  assert.strictEqual(r3.phase, 'playing');
  assert.strictEqual(r3.round, 2);

  // reconnect: a new connection with the same player id gets the game back
  const again = { code: null, last: null, send(o) { if (o.t === 'state') this.last = o; } };
  game.onClose(othC);
  assert.strictEqual(r3.players.find((p) => p.id === othC.pid).connected, false);
  game.handle(again, { t: 'hello', pid: othC.pid, name: 'Sam' });
  game.handle(again, { t: 'join', pid: othC.pid, code: r3.code });
  assert.ok(again.last && again.last.hand.length === 13);
}

// ---- invitations expire, and going offline removes you from the list
{
  const x = client('Xena');
  const y = client('Yash');
  x.say({ t: 'hello' });
  y.say({ t: 'hello' });
  x.say({ t: 'invite', to: y.pid });
  const inv = y.invites[0];
  game.endInvite(game.invites.get(inv.id), 'expired');
  assert.strictEqual(y.ended[0].reason, 'expired');
  y.say({ t: 'inviteReply', id: inv.id, accept: true });
  assert.ok(y.ended.length === 2, 'late answer is told the invite is gone');
  assert.strictEqual(game.rooms.get(x.last.code).players.length, 1);
  game.onClose(y);
  assert.ok(!x.online.some((u) => u.name === 'Yash'));
}

console.log('game: all tests passed');
process.exit(0);
