'use strict';
const assert = require('assert');
const R = require('../rules');

// helper: card id from suit (0 S,1 H,2 D,3 C) and rank (1..13), deck copy 0/1
const c = (suit, rank, copy = 0) => copy * 52 + suit * 13 + (rank - 1);
const JOK = 104;

// pure sequences
assert.ok(R.pureSeq([c(1, 4), c(1, 5), c(1, 6)]));
assert.ok(R.pureSeq([c(1, 1), c(1, 2), c(1, 3)]), 'A-2-3');
assert.ok(R.pureSeq([c(1, 12), c(1, 13), c(1, 1)]), 'Q-K-A');
assert.ok(!R.pureSeq([c(1, 13), c(1, 1), c(1, 2)]), 'K-A-2 must fail');
assert.ok(!R.pureSeq([c(1, 4), c(2, 5), c(1, 6)]), 'mixed suits');
assert.ok(!R.pureSeq([c(1, 4), c(1, 5), JOK]), 'joker not allowed');
assert.ok(!R.pureSeq([c(1, 4), c(1, 5)]), 'too short');

// sequence with jokers (wild rank 9 here)
const wild = 9;
assert.ok(R.seqWithJokers([c(0, 4), JOK, c(0, 6)], wild));
assert.ok(R.seqWithJokers([c(0, 4), c(2, 9), c(0, 6)], wild), 'wild-rank card as joker');
assert.ok(R.seqWithJokers([c(0, 12), c(0, 13), JOK], wild), 'Q K joker');
assert.ok(R.seqWithJokers([c(0, 13), JOK, JOK], wild));
assert.ok(!R.seqWithJokers([c(0, 4), c(1, 5), JOK], wild), 'suit mismatch');
assert.ok(!R.seqWithJokers([JOK, JOK, c(2, 9)], wild), 'no natural card');
assert.ok(!R.seqWithJokers([c(0, 2), c(0, 8), JOK], wild), 'gap too big');

// sets
assert.ok(R.validSet([c(0, 7), c(1, 7), c(2, 7)], wild));
assert.ok(R.validSet([c(0, 7), c(1, 7), c(2, 7), c(3, 7)], wild));
assert.ok(R.validSet([c(0, 7), c(1, 7), JOK], wild));
assert.ok(!R.validSet([c(0, 7), c(0, 7, 1), c(2, 7)], wild), 'duplicate suit');
assert.ok(!R.validSet([c(0, 7), c(1, 8), c(2, 7)], wild));
assert.ok(!R.validSet([c(0, 7), c(1, 7)], wild));

// classify
assert.strictEqual(R.classify([c(1, 4), c(1, 5), c(1, 6)], wild), 'pure');
assert.strictEqual(R.classify([c(1, 4), JOK, c(1, 6)], wild), 'seq');
assert.strictEqual(R.classify([c(0, 7), c(1, 7), c(2, 7)], wild), 'set');
assert.strictEqual(R.classify([c(0, 7), c(1, 8), c(2, 3)], wild), null);

// declare: 13 cards in groups + 1 finish card
const hand = [
  c(1, 4), c(1, 5), c(1, 6),         // pure
  c(0, 8), JOK, c(0, 10),            // seq with joker
  c(0, 7), c(1, 7), c(2, 7),         // set
  c(3, 2), c(3, 3), c(3, 4), c(3, 5),// pure (4 cards)
  c(2, 13),                          // finish
];
const groups = [
  [c(1, 4), c(1, 5), c(1, 6)],
  [c(0, 8), JOK, c(0, 10)],
  [c(0, 7), c(1, 7), c(2, 7)],
  [c(3, 2), c(3, 3), c(3, 4), c(3, 5)],
];
assert.ok(R.checkDeclare(hand, groups, c(2, 13), wild));
assert.ok(!R.checkDeclare(hand, groups.slice(0, 3), c(2, 13), wild), 'missing cards');
assert.ok(!R.checkDeclare(hand, groups, c(1, 4), wild), 'cards not matching');
// no pure sequence
const noPure = [
  [c(0, 8), JOK, c(0, 10)], [c(1, 4), JOK + 1, c(1, 6)],
  [c(0, 7), c(1, 7), c(2, 7)], [c(3, 2), c(3, 3), JOK - 0 === 0 ? 0 : c(3, 4), c(3, 5)],
];
assert.ok(!R.checkDeclare(hand, noPure, c(2, 13), wild));

// points
assert.strictEqual(R.pointsOf(c(0, 1), wild), 10);
assert.strictEqual(R.pointsOf(c(0, 13), wild), 10);
assert.strictEqual(R.pointsOf(c(0, 5), wild), 5);
assert.strictEqual(R.pointsOf(JOK, wild), 0);
assert.strictEqual(R.pointsOf(c(0, 9), wild), 0, 'wild rank is worth 0');

// showPoints
const h13 = hand.slice(0, 13);
assert.strictEqual(R.showPoints(h13, groups, wild), 0);
// only a pure sequence and a set: set does not count (no second sequence)
const onlyPure = [[c(1, 4), c(1, 5), c(1, 6)], [c(0, 7), c(1, 7), c(2, 7)]];
const expected = h13.filter((id) => ![c(1, 4), c(1, 5), c(1, 6)].includes(id))
  .reduce((s, id) => s + R.pointsOf(id, wild), 0);
assert.strictEqual(R.showPoints(h13, onlyPure, wild), Math.min(80, expected));
// no groups: capped at 80
const heavy = [c(0, 13), c(1, 13), c(2, 13), c(3, 13), c(0, 12), c(1, 12), c(2, 12), c(3, 12), c(0, 11), c(1, 11), c(2, 11), c(3, 11), c(0, 10)];
assert.strictEqual(R.showPoints(heavy, [], wild), 80);
// cheating attempt: group using cards not in hand
assert.strictEqual(R.showPoints(heavy, [[c(1, 4), c(1, 5), c(1, 6)]], wild), 80);

// deck
const d = R.shuffle(R.buildDeck());
assert.strictEqual(d.length, 106);
assert.strictEqual(new Set(d).size, 106);

console.log('rules: all tests passed');
