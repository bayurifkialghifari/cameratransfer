package com.karuhundeveloper.cameratransfer.codec

/**
 * GF(2^8) field arithmetic with primitive polynomial x^8 + x^4 + x^3 + x^2 + 1 (0x11D).
 * Pure Kotlin with zero Android dependencies.
 */
object GaloisField {
    private const val PRIMITIVE = 0x11D
    private val expTable = IntArray(512)
    private val logTable = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            expTable[i] = x
            logTable[x] = i
            x = x shl 1
            if (x >= 256) x = x xor PRIMITIVE
        }
        for (i in 255 until 512) {
            expTable[i] = expTable[i - 255]
        }
    }

    fun exp(index: Int): Int = expTable[(index % 255 + 255) % 255]

    fun log(value: Int): Int {
        require(value in 1..255) { "log(0) is undefined in GF(256)" }
        return logTable[value]
    }

    fun add(a: Int, b: Int): Int = (a xor b) and 0xFF

    fun mul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return expTable[logTable[a and 0xFF] + logTable[b and 0xFF]]
    }

    fun div(a: Int, b: Int): Int {
        require(b != 0) { "Division by zero in GF(256)" }
        if (a == 0) return 0
        return expTable[logTable[a and 0xFF] - logTable[b and 0xFF] + 255]
    }

    fun inverse(a: Int): Int {
        require(a != 0) { "Inverse of zero in GF(256)" }
        return expTable[255 - logTable[a and 0xFF]]
    }

    fun pow(a: Int, power: Int): Int {
        if (power == 0) return 1
        if (a == 0) return 0
        return expTable[(logTable[a and 0xFF] * power) % 255]
    }

    /** Polynomial evaluation at x; poly[0] is the highest-degree coefficient. */
    fun polyEval(poly: IntArray, x: Int): Int {
        var result = 0
        for (coeff in poly) {
            result = mul(result, x) xor (coeff and 0xFF)
        }
        return result
    }

    /** Polynomial multiplication; highest-degree coefficient first. */
    fun polyMul(p: IntArray, q: IntArray): IntArray {
        val result = IntArray(p.size + q.size - 1)
        for (i in p.indices) {
            if (p[i] == 0) continue
            for (j in q.indices) {
                result[i + j] = result[i + j] xor mul(p[i], q[j])
            }
        }
        return result
    }

    /** Polynomial scale by GF(256) scalar. */
    fun polyScale(p: IntArray, scalar: Int): IntArray {
        if (scalar == 0) return intArrayOf(0)
        return IntArray(p.size) { mul(p[it], scalar) }
    }

    /** Polynomial addition; highest-degree coefficient first. */
    fun polyAdd(p: IntArray, q: IntArray): IntArray {
        val len = maxOf(p.size, q.size)
        val result = IntArray(len)
        val pOff = len - p.size
        val qOff = len - q.size
        for (i in p.indices) result[i + pOff] = result[i + pOff] xor (p[i] and 0xFF)
        for (i in q.indices) result[i + qOff] = result[i + qOff] xor (q[i] and 0xFF)
        return result
    }
}
