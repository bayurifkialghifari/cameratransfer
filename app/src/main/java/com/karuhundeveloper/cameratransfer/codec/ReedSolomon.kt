package com.karuhundeveloper.cameratransfer.codec

/**
 * Systematic Reed-Solomon codec over GF(2^8) using generator roots alpha^0 .. alpha^(ecc-1).
 * Uses Berlekamp-Massey + Chien search + Forney's algorithm.
 */
object ReedSolomon {

    data class DecodeResult(
        val data: ByteArray,
        val errorsCorrected: Int,
    )

    private fun generatorPoly(eccSymbols: Int): IntArray {
        var g = intArrayOf(1)
        for (i in 0 until eccSymbols) {
            g = GaloisField.polyMul(g, intArrayOf(1, GaloisField.exp(i)))
        }
        return g
    }

    /** Encodes [data] and returns codeword of length data.size + eccSymbols (<= 255). */
    fun encode(data: ByteArray, eccSymbols: Int): ByteArray {
        require(eccSymbols > 0 && data.size + eccSymbols <= 255) {
            "Invalid RS block: data=${data.size}, ecc=$eccSymbols"
        }
        val gen = generatorPoly(eccSymbols)
        val buffer = IntArray(data.size + eccSymbols)
        for (i in data.indices) {
            buffer[i] = data[i].toInt() and 0xFF
        }
        for (i in data.indices) {
            val coef = buffer[i]
            if (coef != 0) {
                for (j in 1 until gen.size) {
                    buffer[i + j] = buffer[i + j] xor GaloisField.mul(gen[j], coef)
                }
            }
        }
        val out = ByteArray(data.size + eccSymbols)
        System.arraycopy(data, 0, out, 0, data.size)
        for (i in 0 until eccSymbols) {
            out[data.size + i] = buffer[data.size + i].toByte()
        }
        return out
    }

    /**
     * Decodes a codeword of length N <= 255 with [eccSymbols] parity bytes.
     * Returns null when the error count exceeds eccSymbols / 2.
     */
    fun decode(codeword: ByteArray, eccSymbols: Int): DecodeResult? {
        val n = codeword.size
        if (eccSymbols <= 0 || n <= eccSymbols || n > 255) return null

        val msg = IntArray(n) { codeword[it].toInt() and 0xFF }
        val syndromes = IntArray(eccSymbols)
        var hasError = false
        for (i in 0 until eccSymbols) {
            val s = GaloisField.polyEval(msg, GaloisField.exp(i))
            syndromes[i] = s
            if (s != 0) hasError = true
        }

        if (!hasError) {
            return DecodeResult(codeword.copyOfRange(0, n - eccSymbols), 0)
        }

        // Berlekamp-Massey to find error locator polynomial (highest degree first).
        var errLoc = intArrayOf(1)
        var oldLoc = intArrayOf(1)
        for (i in 0 until eccSymbols) {
            var delta = syndromes[i]
            for (j in 1 until errLoc.size) {
                delta = delta xor GaloisField.mul(errLoc[errLoc.size - 1 - j], syndromes[i - j])
            }
            oldLoc = oldLoc.copyOf(oldLoc.size + 1)
            if (delta != 0) {
                if (oldLoc.size > errLoc.size) {
                    val newLoc = GaloisField.polyScale(oldLoc, delta)
                    oldLoc = GaloisField.polyScale(errLoc, GaloisField.inverse(delta))
                    errLoc = newLoc
                }
                errLoc = GaloisField.polyAdd(errLoc, GaloisField.polyScale(oldLoc, delta))
            }
        }

        val errCount = errLoc.size - 1
        if (errCount == 0 || errCount * 2 > eccSymbols) return null

        // Chien search for error positions.
        // Lambda(x) = prod (1 - X_k * x) where X_k = alpha^(n - 1 - pos_k).
        // Therefore evaluating at x = X_k^-1 = alpha^(-power) gives Lambda(alpha^-power) = 0.
        val errPositions = IntArray(errCount)
        var found = 0
        for (pos in 0 until n) {
            val power = n - 1 - pos
            val xInv = GaloisField.exp(-power)
            if (GaloisField.polyEval(errLoc, xInv) == 0) {
                if (found >= errCount) return null
                errPositions[found++] = pos
            }
        }
        if (found != errCount) return null

        // Error evaluator polynomial Omega(x) = S(x) * Lambda(x) mod x^eccSymbols.
        val revSyndromes = IntArray(eccSymbols) { syndromes[eccSymbols - 1 - it] }
        val product = GaloisField.polyMul(revSyndromes, errLoc)
        val omegaStart = maxOf(0, product.size - eccSymbols)
        val errEval = product.copyOfRange(omegaStart, product.size)

        // X_k = alpha^(n - 1 - pos_k), X_k^-1 = alpha^(-(n - 1 - pos_k)) for fcr = 0.
        val xList = IntArray(errCount) { idx ->
            GaloisField.exp(n - 1 - errPositions[idx])
        }
        val xInvList = IntArray(errCount) { idx ->
            GaloisField.exp(-(n - 1 - errPositions[idx]))
        }

        for (i in 0 until errCount) {
            val xiInv = xInvList[i]
            var denom = 1
            for (j in 0 until errCount) {
                if (i == j) continue
                val term = 1 xor GaloisField.mul(xList[j], xiInv)
                if (term == 0) return null
                denom = GaloisField.mul(denom, term)
            }
            val num = GaloisField.polyEval(errEval, xiInv)
            // Lambda'(X_i^-1) = X_i * prod_{j!=i}(1 xor X_j * X_i^-1); with fcr = 0,
            // magnitude = X_i * Omega(X_i^-1) / Lambda'(X_i^-1) = Omega(X_i^-1) / denom.
            val magnitude = GaloisField.div(num, denom)
            msg[errPositions[i]] = msg[errPositions[i]] xor magnitude
        }

        // Verify all syndromes are zero after correction.
        for (i in 0 until eccSymbols) {
            if (GaloisField.polyEval(msg, GaloisField.exp(i)) != 0) return null
        }

        val data = ByteArray(n - eccSymbols) { msg[it].toByte() }
        return DecodeResult(data, errCount)
    }
}
