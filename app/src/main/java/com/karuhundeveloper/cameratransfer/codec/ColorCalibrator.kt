package com.karuhundeveloper.cameratransfer.codec

import kotlin.math.max
import kotlin.math.min

/**
 * Per-frame color calibration using the 4 outer swatch strips embedded around the matrix.
 *
 * Compensates for:
 *   - Screen brightness & color temperature (Night Shift, True Tone, warm/cool OLED vs LCD)
 *   - Camera auto-white-balance drift
 *   - Uneven spatial illumination & specular glare via inverse-distance edge interpolation
 */
class ColorCalibrator(
    val colorCount: Int,
    private val edgeRefs: Array<FloatArray>, // [4 edges][colorCount * 3] RGB means
    private val globalRef: FloatArray,       // [colorCount * 3] fallback RGB means
    /** Normalized separation quality in [0, 1]; higher = cleaner palette lock. */
    val confidence: Float,
) {
    /**
     * Classifies captured pixel ([r], [g], [b]) sampled at normalized matrix coordinates
     * ([uNorm], [vNorm]) in [0, 1] x [0, 1] to the closest calibrated palette index.
     */
    fun classify(r: Float, g: Float, b: Float, uNorm: Float, vNorm: Float): Int {
        // Weight each edge inversely by distance to that edge so left/right/top/bottom lighting
        // gradients smoothly adapt the reference colors across the matrix interior.
        val eps = 0.08f
        val wTop = 1f / (vNorm + eps)
        val wRight = 1f / ((1f - uNorm) + eps)
        val wBottom = 1f / ((1f - vNorm) + eps)
        val wLeft = 1f / (uNorm + eps)
        val wSum = wTop + wRight + wBottom + wLeft

        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        for (c in 0 until colorCount) {
            val base = c * 3
            val rr = (edgeRefs[0][base] * wTop + edgeRefs[1][base] * wRight +
                edgeRefs[2][base] * wBottom + edgeRefs[3][base] * wLeft) / wSum
            val rg = (edgeRefs[0][base + 1] * wTop + edgeRefs[1][base + 1] * wRight +
                edgeRefs[2][base + 1] * wBottom + edgeRefs[3][base + 1] * wLeft) / wSum
            val rb = (edgeRefs[0][base + 2] * wTop + edgeRefs[1][base + 2] * wRight +
                edgeRefs[2][base + 2] * wBottom + edgeRefs[3][base + 2] * wLeft) / wSum
            val d = ColorPalette.colorDistSq(r, g, b, rr, rg, rb)
            if (d < bestDist) {
                bestDist = d
                bestIdx = c
            }
        }
        return bestIdx
    }

    fun globalRefRgb(colorIndex: Int): FloatArray {
        val base = colorIndex * 3
        return floatArrayOf(globalRef[base], globalRef[base + 1], globalRef[base + 2])
    }

    companion object {
        /**
         * Builds a live [ColorCalibrator] by sampling every border calibration patch through [homography].
         */
        fun calibrate(
            gridSize: Int,
            colorCount: Int,
            homography: Homography,
            sampleRgb: (x: Float, y: Float, out: FloatArray) -> Unit,
        ): ColorCalibrator {
            val spec = MatrixLayout.specFor(gridSize, colorCount)
            val edgeSums = Array(4) { FloatArray(colorCount * 3) }
            val edgeCounts = Array(4) { IntArray(colorCount) }
            val globalSums = FloatArray(colorCount * 3)
            val globalCounts = IntArray(colorCount)

            val pt = FloatArray(2)
            val rgb = FloatArray(3)
            for (patch in spec.calibrationPatches) {
                homography.project(patch.x + 0.5f, patch.y + 0.5f, pt)
                if (pt[0].isNaN() || pt[1].isNaN()) continue
                sampleRgb(pt[0], pt[1], rgb)
                val base = patch.colorIndex * 3
                edgeSums[patch.edge][base] += rgb[0]
                edgeSums[patch.edge][base + 1] += rgb[1]
                edgeSums[patch.edge][base + 2] += rgb[2]
                edgeCounts[patch.edge][patch.colorIndex]++

                globalSums[base] += rgb[0]
                globalSums[base + 1] += rgb[1]
                globalSums[base + 2] += rgb[2]
                globalCounts[patch.colorIndex]++
            }

            val ideal = ColorPalette.forCount(colorCount)
            val globalRef = FloatArray(colorCount * 3)
            for (c in 0 until colorCount) {
                val base = c * 3
                val cnt = globalCounts[c]
                if (cnt > 0) {
                    globalRef[base] = globalSums[base] / cnt
                    globalRef[base + 1] = globalSums[base + 1] / cnt
                    globalRef[base + 2] = globalSums[base + 2] / cnt
                } else {
                    globalRef[base] = ColorPalette.red(ideal[c]).toFloat()
                    globalRef[base + 1] = ColorPalette.green(ideal[c]).toFloat()
                    globalRef[base + 2] = ColorPalette.blue(ideal[c]).toFloat()
                }
            }

            val edgeRefs = Array(4) { e ->
                FloatArray(colorCount * 3) { idx ->
                    val c = idx / 3
                    val cnt = edgeCounts[e][c]
                    if (cnt > 0) edgeSums[e][idx] / cnt else globalRef[idx]
                }
            }

            // Compute minimum inter-color distance across calibrated global palette as real quality metric.
            var minDist = Float.MAX_VALUE
            for (i in 0 until colorCount) {
                for (j in i + 1 until colorCount) {
                    val d = ColorPalette.colorDist(
                        globalRef[i * 3], globalRef[i * 3 + 1], globalRef[i * 3 + 2],
                        globalRef[j * 3], globalRef[j * 3 + 1], globalRef[j * 3 + 2],
                    )
                    minDist = min(minDist, d)
                }
            }
            // Typical healthy separation for 4-color palette is ~110..200; for 8-color ~75..150.
            val targetFloor = if (colorCount <= 4) 115f else 80f
            val confidence = max(0f, min(1f, minDist / targetFloor))

            return ColorCalibrator(
                colorCount = colorCount,
                edgeRefs = edgeRefs,
                globalRef = globalRef,
                confidence = confidence,
            )
        }
    }
}
