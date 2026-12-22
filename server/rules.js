'use strict';
// Card ids: 0-51 first deck, 52-103 second deck, 104 and 105 printed jokers.
// suit = (id % 52) / 13 -> 0 spades, 1 hearts, 2 diamonds, 3 clubs. rank 1..13 (A..K). Jokers: rank 0.
const crypto = require('crypto');

const suitOf = (id) => (id >= 104 ? 4 : Math.floor((id % 52) / 13));
const rankOf = (id) => (id >= 104 ? 0 : (id % 52) % 13 + 1);
const isJoker = (id, wild) => { const r = rankOf(id); return r === 0 || r === wild; };
const pointsOf = (id, wild) => {
  const r = rankOf(id);
  if (r === 0 || r === wild) return 0;
  return r === 1 || r >= 10 ? 10 : r;
};

function buildDeck() {
  const d = [];
  for (let i = 0; i < 106; i++) d.push(i);
  return d;
}

function shuffle(a) {
  for (let i = a.length - 1; i > 0; i--) {
    const j = crypto.randomInt(i + 1);
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

function consecutive(ranks) {
  const lo = [...ranks].sort((a, b) => a - b);
  if (lo[lo.length - 1] - lo[0] === lo.length - 1) return true;
  if (lo[0] === 1) {
    const hi = lo.slice(1).concat([14]);
    return hi[hi.length - 1] - hi[0] === hi.length - 1;
  }
  return false;
}

function pureSeq(ids) {
  if (ids.length < 3) return false;
  if (ids.some((id) => rankOf(id) === 0)) return false;
  const s = suitOf(ids[0]);
  if (ids.some((id) => suitOf(id) !== s)) return false;
  const ranks = ids.map(rankOf);
  if (new Set(ranks).size !== ranks.length) return false;
  return consecutive(ranks);
}

function seqWithJokers(ids, wild) {
  if (ids.length < 3) return false;
  const nat = ids.filter((id) => !isJoker(id, wild));
  if (nat.length < 1) return false;
  const s = suitOf(nat[0]);
  if (nat.some((id) => suitOf(id) !== s)) return false;
  const ranks = nat.map(rankOf);
  if (new Set(ranks).size !== ranks.length) return false;
  const len = ids.length;
  for (const mode of [0, 1]) {
    const rs = ranks.map((r) => (mode === 1 && r === 1 ? 14 : r));
    const mn = Math.min(...rs);
    const mx = Math.max(...rs);
    const lo = mode === 0 ? 1 : 2;
    const hi = mode === 0 ? 13 : 14;
    const sMin = Math.max(lo, mx - len + 1);
    const sMax = Math.min(mn, hi - len + 1);
    if (sMin <= sMax) return true;
  }
  return false;
}

function validSet(ids, wild) {
  if (ids.length < 3 || ids.length > 4) return false;
  const nat = ids.filter((id) => !isJoker(id, wild));
  if (nat.length < 1) return false;
  const r = rankOf(nat[0]);
  if (nat.some((id) => rankOf(id) !== r)) return false;
  const suits = nat.map(suitOf);
  return new Set(suits).size === suits.length;
}

function classify(ids, wild) {
  if (pureSeq(ids)) return 'pure';
  if (seqWithJokers(ids, wild)) return 'seq';
  if (validSet(ids, wild)) return 'set';
  return null;
}

function cleanGroups(groups) {
  if (!Array.isArray(groups) || groups.length > 20) return null;
  const out = [];
  for (const g of groups) {
    if (!Array.isArray(g) || g.length > 14 || !g.every((x) => Number.isInteger(x))) return null;
    out.push(g);
  }
  return out;
}

// hand has 14 cards: every card must be in exactly one group, or be the finish card.
function checkDeclare(hand, groups, finish, wild) {
  const gs = cleanGroups(groups);
  if (!gs || !Number.isInteger(finish)) return false;
  const all = [].concat(...gs, [finish]);
  if (all.length !== hand.length) return false;
  if (new Set(all).size !== all.length) return false;
  const hs = new Set(hand);
  if (!all.every((id) => hs.has(id))) return false;
  let pure = 0;
  let seqs = 0;
  for (const g of gs) {
    const c = classify(g, wild);
    if (!c) return false;
    if (c === 'pure') { pure++; seqs++; } else if (c === 'seq') seqs++;
  }
  return pure >= 1 && seqs >= 2;
}

// Points for a player who did not declare first (max 80).
function showPoints(hand, groups, wild) {
  const gs = cleanGroups(groups) || [];
  const hs = new Set(hand);
  const used = new Set();
  const valid = [];
  for (const g of gs) {
    if (new Set(g).size !== g.length) continue;
    if (!g.every((id) => hs.has(id) && !used.has(id))) continue;
    const c = classify(g, wild);
    if (c) { valid.push({ g, c }); g.forEach((id) => used.add(id)); }
  }
  const pure = valid.filter((v) => v.c === 'pure');
  const seqCount = valid.filter((v) => v.c !== 'set').length;
  let counted = new Set();
  if (pure.length > 0 && seqCount >= 2) counted = used;
  else if (pure.length > 0) pure.forEach((v) => v.g.forEach((id) => counted.add(id)));
  let dead = 0;
  for (const id of hand) if (!counted.has(id)) dead += pointsOf(id, wild);
  return Math.min(80, dead);
}

module.exports = {
  suitOf, rankOf, isJoker, pointsOf, buildDeck, shuffle,
  pureSeq, seqWithJokers, validSet, classify, checkDeclare, showPoints, cleanGroups,
};
