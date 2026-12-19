package com.karuhundeveloper.cameratransfer.codec

import kotlin.math.abs

/**
 * 3x3 projective homography matrix mapping 2D grid coordinates (u, v) -> image coordinates (x, y).
 * Computed via Direct Linear Transform (DLT) + 8x8 Gaussian elimination with partial pivoting.
 */
class Homography private constructor(
    private val h: DoubleArray, // row-major 3x3, h[8] == 1.0
) {
    /** Projects logical point (u, v) to image coordinates stored in [out] (x, y). */
    fun project(u: Float, v: Float, out: FloatArray) {
        val denom = h[6] * u + h[7] * v + h[8]
        if (abs(denom) < 1e-12) {
            out[0] = Float.NaN
            out[1] = Float.NaN
            return
        }
        val inv = 1.0 / denom
        out[0] = ((h[0] * u + h[1] * v + h[2]) * inv).toFloat()
        out[1] = ((h[3] * u + h[4] * v + h[5]) * inv).toFloat()
    }

    fun projectX(u: Float, v: Float): Float {
        val denom = h[6] * u + h[7] * v + h[8]
        return ((h[0] * u + h[1] * v + h[2]) / denom).toFloat()
    }

    fun projectY(u: Float, v: Float): Float {
        val denom = h[6] * u + h[7] * v + h[8]
        return ((h[3] * u + h[4] * v + h[5]) / denom).toFloat()
    }

    fun toMatrixArray(): DoubleArray = h.copyOf()

    companion object {
        /**
         * Solves for H mapping 4 source points [src] -> 4 destination points [dst].
         * Each array holds 4 FloatArray(2) pairs: TL, TR, BR, BL.
         * Returns null when points are degenerate or collinear.
         */
        fun fromQuad(
            src: Array<FloatArray>,
            dst: Array<FloatArray>,
        ): Homography? {
            // 8x9 augmented linear system A * x = b (with h_22 = 1).
            val a = Array(8) { DoubleArray(9) }
            for (i in 0 until 4) {
                val u = src[i][0].toDouble()
                val v = src[i][1].toDouble()
                val x = dst[i][0].toDouble()
                val y = dst[i][1].toDouble()

                val r0 = i * 2
                a[r0][0] = u
                a[r0][1] = v
                a[r0][2] = 1.0
                a[r0][6] = -u * x
                a[r0][7] = -v * x
                a[r0][8] = x

                val r1 = r0 + 1
                a[r1][3] = u
                a[r1][4] = v
                a[r1][5] = 1.0
                a[r1][6] = -u * y
                a[r1][7] = -v * y
                a[r1][8] = y
            }

            // Gaussian elimination with partial pivoting.
            for (col in 0 until 8) {
                var pivotRow = col
                var maxAbs = abs(a[col][col])
                for (r in col + 1 until 8) {
                    val v = abs(a[r][col])
                    if (v > maxAbs) {
                        maxAbs = v
                        pivotRow = r
                    }
                }
                if (maxAbs < 1e-10) return null
                if (pivotRow != col) {
                    val tmp = a[col]
                    a[col] = a[pivotRow]
                    a[pivotRow] = tmp
                }
                val pivot = a[col][col]
                for (r in col + 1 until 8) {
                    val factor = a[r][col] / pivot
                    if (factor == 0.0) continue
                    for (c in col..8) {
                        a[r][c] -= factor * a[col][c]
                    }
                }
            }

            val h = DoubleArray(9)
            h[8] = 1.0
            for (r in 7 downTo 0) {
                var sum = a[r][8]
                for (c in r + 1 until 8) {
                    sum -= a[r][c] * h[c]
                }
                h[r] = sum / a[r][r]
            }
            return Homography(h)
        }
    }
}
