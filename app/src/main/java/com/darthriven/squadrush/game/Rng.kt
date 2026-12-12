package com.darthriven.squadrush.game

/** Small deterministic random generator (SplitMix64), so a level plays out the same way every time it is generated. */
class Rng(seed: Long) {
    private var state = seed * -0x61c8864680b583ebL + 0x632BE59BD9B4E019L

    fun next(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** Uniform in [0, 1). */
    fun float(): Float = (next() ushr 40).toFloat() / (1 shl 24).toFloat()

    fun range(a: Float, b: Float): Float = a + (b - a) * float()

    fun int(n: Int): Int = if (n <= 1) 0 else ((next() ushr 33) % n).toInt()

    fun intRange(a: Int, bInclusive: Int): Int = a + int(bInclusive - a + 1)

    fun chance(p: Float): Boolean = float() < p

    fun <T> pick(list: List<T>): T = list[int(list.size)]

    /** Picks an index with the given relative weights. */
    fun weighted(weights: FloatArray): Int {
        var total = 0f
        for (w in weights) total += w
        var r = float() * total
        for (i in weights.indices) {
            r -= weights[i]
            if (r <= 0f) return i
        }
        return weights.size - 1
    }
}
