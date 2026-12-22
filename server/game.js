'use strict';
// Game rooms and Indian Rummy flow. Transport-agnostic: a "conn" is { send(obj) }.
const crypto = require('crypto');
const R = require('./rules');

const TURN_MS = 40000;   // time to play a turn
const AFK_MS = 4000;     // time given to a disconnected player's turn
const SHOW_MS = 60000;   // time for the others to show their cards after a declare
const MAX_CHAT = 100;
const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

const rooms = new Map();

function clamp(v, lo, hi, d) {
  const n = parseInt(v, 10);
  if (Number.isNaN(n)) return d;
  return Math.max(lo, Math.min(hi, n));
}
function clean(s, n) {
  return String(s == null ? '' : s).replace(/[\u0000-\u001f\u007f]/g, '').trim().slice(0, n);
}
function makeCode() {
  for (;;) {
    let c = '';
    for (let i = 0; i < 5; i++) c += CODE_CHARS[crypto.randomInt(CODE_CHARS.length)];
    if (!rooms.has(c)) return c;
  }
}
function newPlayer(pid, name, conn) {
  return {
    id: pid, name, conn, connected: true, dcAt: 0, score: 0, hand: [], status: 'active',
    drawn: false, lastDrawn: null, roundPts: 0, misses: 0, left: false, shownGroups: null, lastChat: 0,
  };
}
const active = (room) => room.players.filter((p) => p.status === 'active');
const current = (room) => room.players[room.turn];
const send = (conn, obj) => { if (conn) { try { conn.send(obj); } catch (e) { /* ignore */ } } };

// ------------------------------------------------------------------ presence and invitations

const users = new Map();   // pid -> { pid, name, conn }   (everyone who is online)
const invites = new Map(); // id -> { id, code, from, to, timer }
const INVITE_MS = 60000;

function roomOf(pid) {
  for (const r of rooms.values()) if (r.players.some((p) => p.id === pid && !p.left)) return r;
  return null;
}
function onlineFor(pid) {
  const list = [];
  for (const u of users.values()) {
    if (u.pid === pid) continue;
    list.push({ id: u.pid, name: u.name, status: roomOf(u.pid) ? 'busy' : 'available' });
  }
  list.sort((a, b) => a.name.localeCompare(b.name));
  return list.slice(0, 100);
}
function broadcastOnline() {
  for (const u of users.values()) send(u.conn, { t: 'online', users: onlineFor(u.pid) });
}
function endInvite(inv, reason) {
  if (!invites.has(inv.id)) return;
  clearTimeout(inv.timer);
  invites.delete(inv.id);
  const to = users.get(inv.to);
  if (to) send(to.conn, { t: 'inviteEnd', id: inv.id, reason });
  const room = rooms.get(inv.code);
  if (room && reason === 'expired' && to) sys(room, `${to.name} did not answer the invitation.`);
}
function cancelInvites(match, reason) {
  for (const inv of [...invites.values()]) if (match(inv)) endInvite(inv, reason);
}

function stateFor(room, p) {
  const now = Date.now();
  const timed = room.phase === 'playing' || room.phase === 'showdown';
  const left = timed ? Math.max(0, Math.ceil((room.deadline - now) / 1000)) : 0;
  return {
    t: 'state',
    code: room.code,
    you: p.id,
    phase: room.phase,
    host: room.hostId,
    round: room.round,
    rounds: room.rounds,
    max: room.max,
    players: room.players.map((q) => ({
      id: q.id, name: q.name, score: q.score, cards: q.hand.length, status: q.status,
      connected: q.connected && !q.left, roundPts: q.roundPts,
    })),
    hand: p.hand,
    stock: room.stock.length,
    discardTop: room.discard.length ? room.discard[room.discard.length - 1] : -1,
    discardCount: room.discard.length,
    wild: room.wild,
    turn: room.phase === 'playing' && current(room) ? current(room).id : null,
    turnPhase: room.turnPhase,
    turnLeft: room.phase === 'playing' ? left : 0,
    declarer: room.declarer,
    shown: room.players.filter((q) => q.status === 'shown').map((q) => q.id),
    showLeft: room.phase === 'showdown' ? left : 0,
    results: room.results,
  };
}

function broadcast(room) {
  for (const p of room.players) if (p.connected && !p.left) send(p.conn, stateFor(room, p));
}
function sys(room, text) {
  const m = { t: 'chat', id: 'sys', name: '', text, ts: Date.now() };
  room.chat.push(m);
  if (room.chat.length > MAX_CHAT) room.chat.shift();
  for (const p of room.players) if (p.connected && !p.left) send(p.conn, m);
}

// ------------------------------------------------------------------ timers

function armTimer(room, ms) {
  clearTimeout(room.timer);
  room.deadline = Date.now() + ms;
  room.timer = setTimeout(() => onTimeout(room), ms);
  if (room.timer.unref) room.timer.unref();
}
function startTurn(room) {
  const p = current(room);
  armTimer(room, p.connected ? TURN_MS : AFK_MS);
}
function nextTurn(room) {
  const n = room.players.length;
  for (let i = 1; i <= n; i++) {
    const idx = (room.turn + i) % n;
    if (room.players[idx].status === 'active') {
      room.turn = idx;
      room.turnPhase = 'draw';
      return true;
    }
  }
  return false;
}

function onTimeout(room) {
  if (room.phase === 'showdown') {
    for (const p of active(room)) { p.status = 'timeout'; p.roundPts = 80; }
    finishRound(room, room.players.find((q) => q.id === room.declarer));
    broadcast(room);
    return;
  }
  if (room.phase !== 'playing') return;
  const p = current(room);
  p.misses++;
  if (p.misses >= 3 || p.left) {
    sys(room, `${p.name} was dropped for being away.`);
    doDrop(room, p);
    broadcast(room);
    return;
  }
  if (room.turnPhase === 'draw') doDraw(room, p, 'stock', true);
  if (room.turnPhase === 'discard') {
    const card = p.lastDrawn != null && p.hand.includes(p.lastDrawn) ? p.lastDrawn : p.hand[p.hand.length - 1];
    doDiscard(room, p, card, true);
  }
  broadcast(room);
}

// ------------------------------------------------------------------ round flow

function startRound(room) {
  room.round++;
  room.dealer = (room.dealer + 1) % room.players.length;
  const deck = R.shuffle(R.buildDeck());
  for (const p of room.players) {
    p.hand = []; p.drawn = false; p.lastDrawn = null; p.roundPts = 0; p.misses = 0; p.shownGroups = null;
    p.status = p.left ? 'out' : 'active';
  }
  for (let i = 0; i < 13; i++) for (const p of room.players) if (p.status === 'active') p.hand.push(deck.pop());
  // cut joker: first non-printed-joker card; put it back under the stock
  let top = null;
  while (top === null) {
    const c = deck.pop();
    if (R.rankOf(c) === 0) deck.unshift(c); else top = c;
  }
  room.wild = R.rankOf(top);
  deck.unshift(top);
  room.discard = [deck.pop()];
  room.stock = deck;
  room.declarer = null; room.declGroups = null; room.results = []; room.ranking = [];
  room.phase = 'playing';
  room.turn = room.dealer;
  nextTurn(room);
  startTurn(room);
}

function finishRound(room, winner) {
  clearTimeout(room.timer);
  const results = room.players.map((p) => {
    const isWin = !!winner && p.id === winner.id;
    const pts = isWin || p.status === 'out' ? 0 : p.roundPts;
    p.roundPts = pts;
    p.score += pts;
    return {
      id: p.id, name: p.name, pts, total: p.score,
      status: isWin ? 'winner' : p.status,
      groups: isWin ? (room.declGroups || []) : (p.shownGroups || []),
    };
  });
  room.results = results;
  const last = room.round >= room.rounds;
  room.phase = last ? 'gameEnd' : 'roundEnd';
  if (last) {
    room.ranking = room.players.filter((p) => !p.left)
      .map((p) => ({ id: p.id, name: p.name, total: p.score }))
      .sort((a, b) => a.total - b.total);
  }
  if (winner) sys(room, `${winner.name} won the round.`);
}

function checkEnd(room) {
  if (room.phase !== 'playing') return false;
  const act = active(room);
  if (act.length <= 1) {
    finishRound(room, act[0] || null);
    return true;
  }
  return false;
}

function reshuffle(room) {
  if (room.discard.length <= 1) return;
  const top = room.discard.pop();
  room.stock = R.shuffle(room.discard);
  room.discard = [top];
}

// ------------------------------------------------------------------ actions

function doDraw(room, p, from, auto) {
  if (room.phase !== 'playing' || current(room) !== p || room.turnPhase !== 'draw') return 'It is not your turn to draw.';
  let card;
  if (from === 'discard') {
    if (!room.discard.length) return 'The discard pile is empty.';
    card = room.discard.pop();
  } else {
    if (!room.stock.length) reshuffle(room);
    if (!room.stock.length) return 'No cards left to draw.';
    card = room.stock.pop();
  }
  p.hand.push(card);
  p.drawn = true;
  p.lastDrawn = card;
  room.turnPhase = 'discard';
  if (!auto) p.misses = 0;
  return null;
}

function doDiscard(room, p, card, auto) {
  if (room.phase !== 'playing' || current(room) !== p || room.turnPhase !== 'discard') return 'It is not your turn to discard.';
  const i = p.hand.indexOf(card);
  if (i < 0) return 'You do not hold that card.';
  p.hand.splice(i, 1);
  room.discard.push(card);
  if (!auto) p.misses = 0;
  nextTurn(room);
  startTurn(room);
  return null;
}

function doDrop(room, p) {
  if (p.status !== 'active') return null;
  p.status = 'dropped';
  p.roundPts = p.drawn ? 40 : 20;
  p.hand = [];
  const wasTurn = room.phase === 'playing' && current(room) === p;
  if (room.phase === 'playing') {
    if (!checkEnd(room) && wasTurn) { nextTurn(room); startTurn(room); }
  }
  return null;
}

function doDeclare(room, p, groups, finish) {
  if (room.phase !== 'playing' || current(room) !== p || room.turnPhase !== 'discard') return 'You can only declare after drawing a card.';
  if (R.checkDeclare(p.hand, groups, finish, room.wild)) {
    p.hand = p.hand.filter((c) => c !== finish);
    p.status = 'winner';
    p.roundPts = 0;
    room.declGroups = R.cleanGroups(groups);
    room.declarer = p.id;
    room.phase = 'showdown';
    sys(room, `${p.name} declared! Everyone else: show your cards.`);
    if (!active(room).length) finishRound(room, p);
    else armTimer(room, SHOW_MS);
    return null;
  }
  p.status = 'wrong';
  p.roundPts = 80;
  p.hand = [];
  sys(room, `${p.name} made an invalid declaration (80 points).`);
  if (!checkEnd(room)) { nextTurn(room); startTurn(room); }
  return null;
}

function doShow(room, p, groups) {
  if (room.phase !== 'showdown' || p.status !== 'active') return 'Nothing to show right now.';
  p.roundPts = R.showPoints(p.hand, groups, room.wild);
  p.shownGroups = R.cleanGroups(groups) || [];
  p.status = 'shown';
  if (!active(room).length) finishRound(room, room.players.find((q) => q.id === room.declarer));
  return null;
}

// ------------------------------------------------------------------ messages

function attach(room, p, conn) {
  if (p.conn && p.conn !== conn) { p.conn.code = null; }
  conn.pid = p.id;
  conn.code = room.code;
  p.conn = conn;
  p.connected = true;
  p.dcAt = 0;
  send(conn, { t: 'chatlog', msgs: room.chat });
  broadcast(room);
}

function makeRoom(user, conn) {
  const room = {
    code: makeCode(), hostId: user.pid, rounds: 3, max: 4,
    phase: 'lobby', players: [], round: 0, dealer: -1, turn: 0, turnPhase: 'draw', stock: [], discard: [], wild: -1,
    declarer: null, declGroups: null, results: [], ranking: [], chat: [], timer: null, deadline: 0, touched: Date.now(),
  };
  const p = newPlayer(user.pid, user.name, conn);
  room.players.push(p);
  rooms.set(room.code, room);
  attach(room, p, conn);
  broadcastOnline();
  return room;
}

function onHello(conn, msg) {
  const pid = clean(msg.pid, 64);
  if (pid.length < 8) return send(conn, { t: 'error', msg: 'Invalid player id.' });
  const name = clean(msg.name, 16) || 'Player';
  const old = users.get(pid);
  if (old && old.conn !== conn) { old.conn.code = null; }
  conn.pid = pid;
  users.set(pid, { pid, name, conn });
  broadcastOnline();
}

function onInvite(conn, msg) {
  const u = users.get(conn.pid);
  if (!u || u.conn !== conn) return send(conn, { t: 'error', msg: 'Go online first.' });
  const target = users.get(clean(msg.to, 64));
  if (!target || target.pid === u.pid) return send(conn, { t: 'error', msg: 'That player is not online.' });
  if (roomOf(target.pid)) return send(conn, { t: 'error', msg: `${target.name} is already in a game.` });
  let room = roomOf(u.pid);
  if (room) {
    if (room.phase !== 'lobby') return send(conn, { t: 'error', msg: 'Your game has already started.' });
    if (room.hostId !== u.pid) return send(conn, { t: 'error', msg: 'Only the host can invite players.' });
    const pending = [...invites.values()].filter((i) => i.code === room.code);
    if (room.players.length + pending.length >= room.max) return send(conn, { t: 'error', msg: 'The table is full.' });
    if (pending.some((i) => i.to === target.pid)) return send(conn, { t: 'error', msg: `${target.name} is already invited.` });
  } else {
    room = makeRoom(u, conn);
  }
  const inv = { id: crypto.randomUUID(), code: room.code, from: u.pid, to: target.pid, timer: null };
  inv.timer = setTimeout(() => endInvite(inv, 'expired'), INVITE_MS);
  if (inv.timer.unref) inv.timer.unref();
  invites.set(inv.id, inv);
  send(target.conn, { t: 'invite', id: inv.id, from: u.name });
  sys(room, `Invited ${target.name}.`);
}

function onInviteReply(conn, msg) {
  const inv = invites.get(String(msg.id));
  if (!inv || inv.to !== conn.pid) return send(conn, { t: 'inviteEnd', id: String(msg.id), reason: 'gone' });
  clearTimeout(inv.timer);
  invites.delete(inv.id);
  const room = rooms.get(inv.code);
  const u = users.get(conn.pid);
  if (!room || room.phase !== 'lobby' || !u) return send(conn, { t: 'error', msg: 'That game is no longer available.' });
  if (!msg.accept) { sys(room, `${u.name} declined the invitation.`); return; }
  if (roomOf(conn.pid)) return send(conn, { t: 'error', msg: 'You are already in a game.' });
  if (room.players.length >= room.max) return send(conn, { t: 'error', msg: 'The table is full.' });
  let name = u.name;
  if (room.players.some((q) => q.name.toLowerCase() === name.toLowerCase())) name = `${name} ${room.players.length + 1}`;
  const p = newPlayer(conn.pid, name, conn);
  room.players.push(p);
  room.touched = Date.now();
  attach(room, p, conn);
  sys(room, `${p.name} joined.`);
  broadcastOnline();
}

function onJoin(conn, msg) {
  const pid = clean(msg.pid, 64);
  if (pid.length < 8) return send(conn, { t: 'error', msg: 'Invalid player id.' });
  const room = rooms.get(clean(msg.code, 8).toUpperCase());
  if (!room) return send(conn, { t: 'error', msg: 'Room not found.', fatal: true });
  const existing = room.players.find((p) => p.id === pid);
  if (existing) {
    if (existing.left) return send(conn, { t: 'error', msg: 'You left this room.', fatal: true });
    room.touched = Date.now();
    return attach(room, existing, conn);
  }
  return send(conn, { t: 'error', msg: 'You need an invitation to join a game.' });
}

function removeFromLobby(room, p) {
  room.players = room.players.filter((q) => q !== p);
  if (!room.players.length) {
    clearTimeout(room.timer);
    rooms.delete(room.code);
    cancelInvites((i) => i.code === room.code, 'cancelled');
    broadcastOnline();
    return;
  }
  if (room.hostId === p.id) {
    cancelInvites((i) => i.from === p.id, 'cancelled');
    room.hostId = room.players[0].id;
  }
  broadcastOnline();
}

function onLeave(conn, room, p) {
  conn.code = null;
  conn.pid = null;
  send(conn, { t: 'left' });
  if (room.phase === 'lobby') {
    removeFromLobby(room, p);
    if (rooms.has(room.code)) { sys(room, `${p.name} left.`); broadcast(room); }
    return;
  }
  p.left = true;
  p.connected = false;
  p.conn = null;
  sys(room, `${p.name} left the game.`);
  if (room.phase === 'playing' && p.status === 'active') doDrop(room, p);
  else if (room.phase === 'showdown' && p.status === 'active') {
    p.status = 'timeout'; p.roundPts = 80;
    if (!active(room).length) finishRound(room, room.players.find((q) => q.id === room.declarer));
  }
  broadcast(room);
  broadcastOnline();
}

function onClose(conn) {
  const user = users.get(conn.pid);
  if (user && user.conn === conn) {
    users.delete(conn.pid);
    cancelInvites((i) => i.from === conn.pid || i.to === conn.pid, 'cancelled');
    broadcastOnline();
  }
  const room = rooms.get(conn.code);
  if (!room) return;
  const p = room.players.find((q) => q.id === conn.pid);
  if (!p || p.conn !== conn) return;
  p.connected = false;
  p.dcAt = Date.now();
  if (room.phase === 'playing' && current(room) === p) armTimer(room, AFK_MS);
  broadcast(room);
}

function onStart(room, p) {
  if (room.hostId !== p.id) return 'Only the host can start the game.';
  if (room.phase !== 'lobby') return 'The game has already started.';
  if (room.players.filter((q) => q.connected).length < 2) return 'You need at least 2 players.';
  room.round = 0; room.dealer = -1;
  for (const q of room.players) q.score = 0;
  startRound(room);
  return null;
}

function onNext(room) {
  if (room.phase !== 'roundEnd') return 'The round is not finished yet.';
  if (room.players.filter((q) => !q.left).length < 2) {
    room.phase = 'gameEnd';
    room.ranking = room.players.filter((q) => !q.left).map((q) => ({ id: q.id, name: q.name, total: q.score }));
    return null;
  }
  startRound(room);
  return null;
}

function onAgain(room, p) {
  if (room.hostId !== p.id) return 'Only the host can start a new game.';
  if (room.phase !== 'gameEnd') return 'The game is not over yet.';
  room.players = room.players.filter((q) => !q.left);
  for (const q of room.players) { q.score = 0; q.hand = []; q.status = 'active'; q.roundPts = 0; }
  room.phase = 'lobby'; room.round = 0; room.dealer = -1; room.results = []; room.ranking = [];
  return null;
}

function onChat(room, p, msg) {
  const text = clean(msg.text, 200);
  const now = Date.now();
  if (!text || now - p.lastChat < 400) return null;
  p.lastChat = now;
  const m = { t: 'chat', id: p.id, name: p.name, text, ts: now };
  room.chat.push(m);
  if (room.chat.length > MAX_CHAT) room.chat.shift();
  for (const q of room.players) if (q.connected && !q.left) send(q.conn, m);
  return null;
}

function handle(conn, msg) {
  if (!msg || typeof msg.t !== 'string') return;
  if (msg.t === 'hello') return onHello(conn, msg);
  if (msg.t === 'invite') return onInvite(conn, msg);
  if (msg.t === 'inviteReply') return onInviteReply(conn, msg);
  if (msg.t === 'join') return onJoin(conn, msg);
  if (msg.t === 'ping') return send(conn, { t: 'pong' });
  const room = rooms.get(conn.code);
  const p = room && room.players.find((q) => q.id === conn.pid && q.conn === conn);
  if (!room || !p) return send(conn, { t: 'error', msg: 'You are not in a room.', fatal: true });
  room.touched = Date.now();
  let err = null;
  switch (msg.t) {
    case 'leave': return onLeave(conn, room, p);
    case 'chat': err = onChat(room, p, msg); if (!err) return; break;
    case 'config':
      if (room.hostId !== p.id || room.phase !== 'lobby') err = 'Only the host can change the game settings.';
      else room.rounds = clamp(msg.rounds, 1, 10, room.rounds);
      break;
    case 'start': err = onStart(room, p); break;
    case 'draw': err = doDraw(room, p, msg.from, false); break;
    case 'discard': err = doDiscard(room, p, msg.card, false); break;
    case 'drop':
      if (room.phase !== 'playing' || current(room) !== p || room.turnPhase !== 'draw') err = 'You can only drop at the start of your turn.';
      else { sys(room, `${p.name} dropped.`); doDrop(room, p); }
      break;
    case 'declare': err = doDeclare(room, p, msg.groups, msg.finish); break;
    case 'show': err = doShow(room, p, msg.groups); break;
    case 'next': err = onNext(room); break;
    case 'again': err = onAgain(room, p); break;
    default: err = 'Unknown action.';
  }
  if (err) send(conn, { t: 'error', msg: err });
  else broadcast(room);
}

// Remove empty rooms and players who vanished from a lobby.
function sweep() {
  const now = Date.now();
  for (const [code, room] of rooms) {
    if (room.phase === 'lobby') {
      const gone = room.players.filter((p) => !p.connected && now - p.dcAt > 60000);
      for (const p of gone) removeFromLobby(room, p);
      if (!rooms.has(code)) continue;
    }
    const anyone = room.players.some((p) => p.connected && !p.left);
    if (!anyone && now - room.touched > 10 * 60000) { clearTimeout(room.timer); rooms.delete(code); broadcastOnline(); }
  }
}

module.exports = { handle, onClose, sweep, rooms, users, invites, endInvite };
