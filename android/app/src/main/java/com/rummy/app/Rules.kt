package com.rummy.app

/** Same card rules as the server, used to show hints and check a declaration before sending it. */
object Rules {
    fun suit(id: Int): Int = if (id >= 104) 4 else (id % 52) / 13
    fun rank(id: Int): Int = if (id >= 104) 0 else (id % 52) % 13 + 1

    fun joker(id: Int, wild: Int): Boolean {
        val r = rank(id)
        return r == 0 || r == wild
    }

    fun points(id: Int, wild: Int): Int {
        val r = rank(id)
        return if (r == 0 || r == wild) 0 else if (r == 1 || r >= 10) 10 else r
    }

    private fun consecutive(ranks: List<Int>): Boolean {
        val lo = ranks.sorted()
        if (lo.last() - lo.first() == lo.size - 1) return true
        if (lo.first() == 1) {
            val hi = lo.drop(1) + 14
            return hi.last() - hi.first() == hi.size - 1
        }
        return false
    }

    fun pure(ids: List<Int>): Boolean {
        if (ids.size < 3) return false
        if (ids.any { rank(it) == 0 }) return false
        val s = suit(ids[0])
        if (ids.any { suit(it) != s }) return false
        val ranks = ids.map { rank(it) }
        if (ranks.toSet().size != ranks.size) return false
        return consecutive(ranks)
    }

    fun seq(ids: List<Int>, wild: Int): Boolean {
        if (ids.size < 3) return false
        val nat = ids.filter { !joker(it, wild) }
        if (nat.isEmpty()) return false
        val s = suit(nat[0])
        if (nat.any { suit(it) != s }) return false
        val ranks = nat.map { rank(it) }
        if (ranks.toSet().size != ranks.size) return false
        val len = ids.size
        for (mode in 0..1) {
            val rs = ranks.map { if (mode == 1 && it == 1) 14 else it }
            val mn = rs.min()
            val mx = rs.max()
            val lo = if (mode == 0) 1 else 2
            val hi = if (mode == 0) 13 else 14
            val sMin = maxOf(lo, mx - len + 1)
            val sMax = minOf(mn, hi - len + 1)
            if (sMin <= sMax) return true
        }
        return false
    }

    fun set(ids: List<Int>, wild: Int): Boolean {
        if (ids.size < 3 || ids.size > 4) return false
        val nat = ids.filter { !joker(it, wild) }
        if (nat.isEmpty()) return false
        val r = rank(nat[0])
        if (nat.any { rank(it) != r }) return false
        val suits = nat.map { suit(it) }
        return suits.toSet().size == suits.size
    }

    /** "pure", "seq", "set" or null when the group is not valid. */
    fun classify(ids: List<Int>, wild: Int): String? = when {
        pure(ids) -> "pure"
        seq(ids, wild) -> "seq"
        set(ids, wild) -> "set"
        else -> null
    }
}
