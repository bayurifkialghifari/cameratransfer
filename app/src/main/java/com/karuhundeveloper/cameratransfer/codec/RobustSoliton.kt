package com.karuhundeveloper.cameratransfer.codec

import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Deterministic PRNG + Robust Soliton degree distribution for Luby Transform (LT) fountain coding.
 * Given identical (sessionId, esi, k), encoder and decoder always regenerate the exact same
 * source block neighbor list with zero wire overhead.
 */
object RobustSoliton {

    /** SplitMix64 PRNG — fast, zero-allocation, excellent statistical quality. */
    class Prng(seed: Long) {
        private var state = seed

        fun nextLong(): Long {
            state += -0x61c8864680b583ebL // 0x9E3779B97F4A7C15
            var z = state
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
            return z xor (z ushr 31)
        }

        fun nextDouble(): Double = ((nextLong() ushr 11) * (1.0 / (1L shl 53)))

        fun nextInt(bound: Int): Int {
            require(bound > 0)
            val v = nextLong() and Long.MAX_VALUE
            return (v % bound).toInt()
        }
    }

    /** Build cumulative distribution table for Robust Soliton with parameters (k, c, delta). */
    fun buildCdf(k: Int, c: Double = 0.08, delta: Double = 0.05): DoubleArray {
        if (k <= 1) return doubleArrayOf(1.0)

        val rho = DoubleArray(k + 1)
        rho[1] = 1.0 / k
        for (d in 2..k) {
            rho[d] = 1.0 / (d.toDouble() * (d - 1).toDouble())
        }

        val r = c * ln(k.toDouble() / delta) * sqrt(k.toDouble())
        val spike = if (r > 0.0) (k.toDouble() / r).toInt().coerceIn(1, k) else 1

        val tau = DoubleArray(k + 1)
        if (r > 0.0) {
            for (d in 1 until spike) {
                tau[d] = r / (d.toDouble() * k.toDouble())
            }
            tau[spike] = (r * ln(r / delta)) / k.toDouble()
        }

        val mu = DoubleArray(k + 1)
        var z = 0.0
        for (d in 1..k) {
            mu[d] = rho[d] + tau[d]
            z += mu[d]
        }

        val cdf = DoubleArray(k)
        var acc = 0.0
        for (d in 1..k) {
            acc += mu[d] / z
            cdf[d - 1] = acc
        }
        cdf[k - 1] = 1.0
        return cdf
    }

    /**
     * Generates sorted unique neighbor indices in [0, k) for a given encoding symbol ID (esi).
     * Systematic packets (esi in 0 until k) map directly to single block [esi].
     */
    fun neighborsForEsi(
        sessionId: Int,
        esi: Int,
        k: Int,
        cdf: DoubleArray,
    ): IntArray {
        if (k <= 1) return intArrayOf(0)
        if (esi in 0 until k) return intArrayOf(esi)

        val seed = ((sessionId.toLong() and 0xFFFFL) shl 40) xor
            (esi.toLong() and 0xFFFFFFFFL) xor
            (k.toLong() * 0x517CC1B727220A95L)
        val rng = Prng(seed)

        // Sample degree from Robust Soliton CDF, capped mildly for mobile speed on very large K.
        val u = rng.nextDouble()
        var deg = 1
        var lo = 0
        var hi = cdf.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cdf[mid] < u) lo = mid + 1 else hi = mid
        }
        deg = min(lo + 1, k)
        // Avoid degenerate degree 0 or excessive degree when GF(2) GE handles cycles cleanly.
        val maxDeg = min(k, maxOf(8, min(48, (k / 4) + 6)))
        if (deg > maxDeg) {
            deg = 2 + rng.nextInt(maxDeg - 1)
        }
        // In the rateless parity pass (after systematic pass 0..k-1), prefer degree >= 2 when k >= 4
        // so parity symbols combine missing source blocks instead of repeating singletons.
        if (deg == 1 && k >= 4) {
            deg = 2 + rng.nextInt(min(k - 1, maxOf(2, k / 2)))
        }

        // Select [deg] unique indices via partial Fisher-Yates / rejection set.
        if (deg == 1) return intArrayOf(rng.nextInt(k))
        val selected = HashSet<Int>(deg * 2)
        while (selected.size < deg) {
            selected.add(rng.nextInt(k))
        }
        return selected.toIntArray().also { it.sort() }
    }
}
