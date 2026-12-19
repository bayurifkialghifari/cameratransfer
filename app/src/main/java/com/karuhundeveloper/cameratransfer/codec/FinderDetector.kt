package com.karuhundeveloper.cameratransfer.codec

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin finder pattern detector for AirGapStream's 4 corner 7x7 nested squares.
 *
 * Pipeline:
 *   1. Fast integral-image adaptive binarization (handles glare & uneven room lighting).
 *   2. Horizontal 1:1:3:1:1 run-length scanner across adaptive scanlines.
 *   3. Vertical + diagonal confirmation at candidate centers.
 *   4. Centroid clustering + convex 4-corner quad selection.
 *   5. Rotation-invariant TL corner resolution using the asymmetric (7,7) orientation marker.
 */
object FinderDetector {

    data class DetectedQuad(
        /** Ordered TL, TR, BR, BL in input image pixel coordinates (finder centers). */
        val finderCenters: Array<FloatArray>,
        /** Projected outer matrix corners (0,0), (G,0), (G,G), (0,G) for UI overlay drawing. */
        val outerCorners: Array<FloatArray>,
        /** Homography mapping ideal grid coordinates (u, v) in [0, G] -> image pixels (x, y). */
        val homography: Homography,
        /** Orientation confidence (higher means cleaner TL marker contrast). */
        val orientationContrast: Float,
    )

    private class FinderCandidate(
        var x: Float,
        var y: Float,
        var moduleSize: Float,
        var count: Int = 1,
    )

    fun detect(
        luma: ByteArray,
        width: Int,
        height: Int,
        gridSize: Int,
    ): DetectedQuad? {
        if (width < 48 || height < 48 || luma.size < width * height) return null

        // Build integral image for O(1) local-mean adaptive thresholding.
        val stride = width + 1
        val integral = IntArray(stride * (height + 1))
        for (y in 0 until height) {
            var rowSum = 0
            val srcOff = y * width
            val dstOff = (y + 1) * stride
            val prevOff = y * stride
            for (x in 0 until width) {
                rowSum += luma[srcOff + x].toInt() and 0xFF
                integral[dstOff + x + 1] = integral[prevOff + x + 1] + rowSum
            }
        }

        // Window radius tuned relative to frame dimension (~6% of min side).
        val winRadius = (min(width, height) / 16).coerceIn(12, 56)
        val binary = BooleanArray(width * height) // true = dark (black)
        val bias = 6
        for (y in 0 until height) {
            val y0 = max(0, y - winRadius)
            val y1 = min(height - 1, y + winRadius)
            val row0 = y0 * stride
            val row1 = (y1 + 1) * stride
            val outOff = y * width
            val srcOff = y * width
            for (x in 0 until width) {
                val x0 = max(0, x - winRadius)
                val x1 = min(width - 1, x + winRadius)
                val area = (x1 - x0 + 1) * (y1 - y0 + 1)
                val sum = integral[row1 + x1 + 1] - integral[row0 + x1 + 1] -
                    integral[row1 + x0] + integral[row0 + x0]
                val mean = sum / area
                val lum = luma[srcOff + x].toInt() and 0xFF
                binary[outOff + x] = lum < (mean - bias) && lum < 228
            }
        }

        // Scan horizontal lines for 1:1:3:1:1 dark-light-dark-light-dark pattern.
        val candidates = ArrayList<FinderCandidate>()
        val skipRows = max(1, min(width, height) / 220)
        val counts = IntArray(5)

        var y = skipRows
        while (y < height - skipRows) {
            counts.fill(0)
            var state = 0
            val rowOff = y * width
            for (x in 0 until width) {
                val dark = binary[rowOff + x]
                if (dark) {
                    if ((state and 1) == 1) state++
                    counts[state]++
                } else {
                    if ((state and 1) == 0) {
                        if (state == 4) {
                            if (foundRatio(counts)) {
                                val modSize = (counts[0] + counts[1] + counts[2] + counts[3] + counts[4]) / 7f
                                val cx = x - counts[4] - counts[3] - counts[2] * 0.5f
                                handleCandidate(binary, width, height, cx, y.toFloat(), modSize, candidates)
                            }
                            counts[0] = counts[2]
                            counts[1] = counts[3]
                            counts[2] = counts[4]
                            counts[3] = 1
                            counts[4] = 0
                            state = 3
                        } else {
                            state++
                            counts[state]++
                        }
                    } else {
                        counts[state]++
                    }
                }
            }
            if (state == 4 && foundRatio(counts)) {
                val modSize = (counts[0] + counts[1] + counts[2] + counts[3] + counts[4]) / 7f
                val cx = width - counts[4] - counts[3] - counts[2] * 0.5f
                handleCandidate(binary, width, height, cx, y.toFloat(), modSize, candidates)
            }
            y += skipRows
        }

        // Keep strong candidates (confirmed across multiple scanlines) sorted by hit count.
        val filtered = candidates
            .filter { it.count >= 2 }
            .sortedByDescending { it.count }
            .take(12)
        if (filtered.size < 4) return null

        val bestQuad = selectBestQuad(filtered, width, height) ?: return null
        return resolveOrientationAndHomography(luma, width, height, gridSize, bestQuad)
    }

    private fun foundRatio(counts: IntArray): Boolean {
        var total = 0
        for (i in 0 until 5) {
            if (counts[i] == 0) return false
            total += counts[i]
        }
        if (total < 7) return false
        val moduleSize = total / 7f
        val maxVariance = moduleSize * 0.72f
        return abs(moduleSize - counts[0]) < maxVariance &&
            abs(moduleSize - counts[1]) < maxVariance &&
            abs(3f * moduleSize - counts[2]) < maxVariance * 2.35f &&
            abs(moduleSize - counts[3]) < maxVariance &&
            abs(moduleSize - counts[4]) < maxVariance
    }

    private fun handleCandidate(
        binary: BooleanArray,
        w: Int,
        h: Int,
        cx: Float,
        cy: Float,
        modSize: Float,
        candidates: MutableList<FinderCandidate>,
    ) {
        val xi = cx.toInt().coerceIn(0, w - 1)
        val yi = cy.toInt().coerceIn(0, h - 1)
        if (!binary[yi * w + xi]) return

        // Vertical confirmation pass.
        val refinedY = crossCheckVertical(binary, w, h, xi, yi, modSize) ?: return
        val refinedX = crossCheckHorizontal(binary, w, h, xi, refinedY.toInt(), modSize) ?: return
        if (!crossCheckDiagonal(binary, w, h, refinedX.toInt(), refinedY.toInt(), modSize)) return

        // Merge with existing nearby cluster.
        val mergeRadius = max(4f, modSize * 2.2f)
        for (c in candidates) {
            if (hypot(c.x - refinedX, c.y - refinedY) <= mergeRadius) {
                val n = c.count + 1
                c.x = (c.x * c.count + refinedX) / n
                c.y = (c.y * c.count + refinedY) / n
                c.moduleSize = (c.moduleSize * c.count + modSize) / n
                c.count = n
                return
            }
        }
        candidates.add(FinderCandidate(refinedX, refinedY, modSize, 1))
    }

    private fun crossCheckVertical(
        binary: BooleanArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
        expectedMod: Float,
    ): Float? {
        val counts = IntArray(5)
        var y = cy
        while (y >= 0 && binary[y * w + cx]) { counts[2]++; y-- }
        if (y < 0) return null
        while (y >= 0 && !binary[y * w + cx]) { counts[1]++; y-- }
        if (y < 0) return null
        while (y >= 0 && binary[y * w + cx]) { counts[0]++; y-- }

        y = cy + 1
        while (y < h && binary[y * w + cx]) { counts[2]++; y++ }
        if (y >= h) return null
        while (y < h && !binary[y * w + cx]) { counts[3]++; y++ }
        if (y >= h) return null
        while (y < h && binary[y * w + cx]) { counts[4]++; y++ }

        if (!foundRatio(counts)) return null
        val total = counts[0] + counts[1] + counts[2] + counts[3] + counts[4]
        if (abs(total - expectedMod * 7f) > expectedMod * 3.5f) return null
        return y - counts[4] - counts[3] - counts[2] * 0.5f
    }

    private fun crossCheckHorizontal(
        binary: BooleanArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
        expectedMod: Float,
    ): Float? {
        if (cy !in 0 until h) return null
        val row = cy * w
        val counts = IntArray(5)
        var x = cx
        while (x >= 0 && binary[row + x]) { counts[2]++; x-- }
        if (x < 0) return null
        while (x >= 0 && !binary[row + x]) { counts[1]++; x-- }
        if (x < 0) return null
        while (x >= 0 && binary[row + x]) { counts[0]++; x-- }

        x = cx + 1
        while (x < w && binary[row + x]) { counts[2]++; x++ }
        if (x >= w) return null
        while (x < w && !binary[row + x]) { counts[3]++; x++ }
        if (x >= w) return null
        while (x < w && binary[row + x]) { counts[4]++; x++ }

        if (!foundRatio(counts)) return null
        val total = counts[0] + counts[1] + counts[2] + counts[3] + counts[4]
        if (abs(total - expectedMod * 7f) > expectedMod * 3.5f) return null
        return x - counts[4] - counts[3] - counts[2] * 0.5f
    }

    private fun crossCheckDiagonal(
        binary: BooleanArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
        expectedMod: Float,
    ): Boolean {
        val counts = IntArray(5)
        var i = 0
        while (cy - i >= 0 && cx - i >= 0 && binary[(cy - i) * w + (cx - i)]) { counts[2]++; i++ }
        if (cy - i < 0 || cx - i < 0) return false
        while (cy - i >= 0 && cx - i >= 0 && !binary[(cy - i) * w + (cx - i)]) { counts[1]++; i++ }
        if (cy - i < 0 || cx - i < 0) return false
        while (cy - i >= 0 && cx - i >= 0 && binary[(cy - i) * w + (cx - i)]) { counts[0]++; i++ }

        i = 1
        while (cy + i < h && cx + i < w && binary[(cy + i) * w + (cx + i)]) { counts[2]++; i++ }
        if (cy + i >= h || cx + i >= w) return false
        while (cy + i < h && cx + i < w && !binary[(cy + i) * w + (cx + i)]) { counts[3]++; i++ }
        if (cy + i >= h || cx + i >= w) return false
        while (cy + i < h && cx + i < w && binary[(cy + i) * w + (cx + i)]) { counts[4]++; i++ }

        val total = counts[0] + counts[1] + counts[2] + counts[3] + counts[4]
        if (total < 6) return false
        val mod = total / 7f
        return abs(mod - expectedMod * 1.414f) < expectedMod * 2.0f &&
            counts[0] > 0 && counts[1] > 0 && counts[2] > 0 && counts[3] > 0 && counts[4] > 0
    }

    private fun selectBestQuad(
        candidates: List<FinderCandidate>,
        width: Int,
        height: Int,
    ): Array<FinderCandidate>? {
        var bestScore = -1f
        var best: Array<FinderCandidate>? = null
        val n = min(candidates.size, 10)
        val minArea = (min(width, height) * 0.14f).let { it * it }

        for (a in 0 until n) {
            for (b in a + 1 until n) {
                for (c in b + 1 until n) {
                    for (d in c + 1 until n) {
                        val pts = orderClockwise(
                            listOf(candidates[a], candidates[b], candidates[c], candidates[d]),
                        )
                        if (!isConvex(pts)) continue
                        val area = quadArea(pts)
                        if (area < minArea) continue

                        val avgMod = (pts[0].moduleSize + pts[1].moduleSize + pts[2].moduleSize + pts[3].moduleSize) * 0.25f
                        var modSpread = 0f
                        for (p in pts) modSpread = max(modSpread, abs(p.moduleSize - avgMod) / max(1f, avgMod))
                        if (modSpread > 0.45f) continue

                        // Score favors strong hit counts and consistent module sizes + reasonable area.
                        val hitScore = pts.sumOf { it.count }.toFloat()
                        val score = hitScore * (1.2f - modSpread) * (area / (width.toFloat() * height)).coerceIn(0.05f, 0.8f)
                        if (score > bestScore) {
                            bestScore = score
                            best = pts
                        }
                    }
                }
            }
        }
        return best
    }

    private fun orderClockwise(pts: List<FinderCandidate>): Array<FinderCandidate> {
        val cx = pts.map { it.x }.average().toFloat()
        val cy = pts.map { it.y }.average().toFloat()
        return pts.sortedBy { atan2((it.y - cy).toDouble(), (it.x - cx).toDouble()) }.toTypedArray()
    }

    private fun isConvex(pts: Array<FinderCandidate>): Boolean {
        var sign = 0
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val p2 = pts[(i + 2) % 4]
            val cross = (p1.x - p0.x) * (p2.y - p1.y) - (p1.y - p0.y) * (p2.x - p1.x)
            if (abs(cross) < 1f) return false
            val s = if (cross > 0f) 1 else -1
            if (sign == 0) sign = s else if (sign != s) return false
        }
        return true
    }

    private fun quadArea(pts: Array<FinderCandidate>): Float {
        var sum = 0f
        for (i in 0 until 4) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            sum += p0.x * p1.y - p1.x * p0.y
        }
        return abs(sum) * 0.5f
    }

    /**
     * Tries all 4 cyclic rotations of the quad and selects the rotation where cell (7, 7)
     * carries the dark orientation cue relative to the white separator corners at TR/BR/BL.
     */
    private fun resolveOrientationAndHomography(
        luma: ByteArray,
        width: Int,
        height: Int,
        gridSize: Int,
        ordered: Array<FinderCandidate>,
    ): DetectedQuad? {
        val idealCenters = MatrixLayout.finderCenters(gridSize)
        val tmp = FloatArray(2)
        val s = MatrixLayout.FINDER_SIZE + 0.5f
        val e = gridSize - MatrixLayout.FINDER_SIZE - 0.5f
        val markerCoords = arrayOf(
            floatArrayOf(s, s), // TL orientation marker (dark)
            floatArrayOf(e, s), // TR separator (white)
            floatArrayOf(e, e), // BR separator (white)
            floatArrayOf(s, e), // BL separator (white)
        )

        var bestContrast = -999f
        var bestH: Homography? = null
        var bestDst: Array<FloatArray>? = null

        for (rot in 0 until 4) {
            val dst = Array(4) { i ->
                val c = ordered[(i + rot) % 4]
                floatArrayOf(c.x, c.y)
            }
            val h = Homography.fromQuad(idealCenters, dst) ?: continue
            val lums = FloatArray(4) { i ->
                h.project(markerCoords[i][0], markerCoords[i][1], tmp)
                sampleLuma(luma, width, height, tmp[0], tmp[1])
            }
            val othersAvg = (lums[1] + lums[2] + lums[3]) / 3f
            val contrast = othersAvg - lums[0]
            if (contrast > bestContrast) {
                bestContrast = contrast
                bestH = h
                bestDst = dst
            }
        }

        val h = bestH ?: return null
        val dst = bestDst ?: return null
        val outer = Array(4) { FloatArray(2) }
        h.project(0f, 0f, outer[0])
        h.project(gridSize.toFloat(), 0f, outer[1])
        h.project(gridSize.toFloat(), gridSize.toFloat(), outer[2])
        h.project(0f, gridSize.toFloat(), outer[3])

        return DetectedQuad(
            finderCenters = dst,
            outerCorners = outer,
            homography = h,
            orientationContrast = bestContrast.coerceAtLeast(0f),
        )
    }

    private fun sampleLuma(luma: ByteArray, w: Int, h: Int, x: Float, y: Float): Float {
        val xi = x.toInt().coerceIn(1, w - 2)
        val yi = y.toInt().coerceIn(1, h - 2)
        var sum = 0
        var count = 0
        for (dy in -1..1) {
            val off = (yi + dy) * w
            for (dx in -1..1) {
                sum += luma[off + xi + dx].toInt() and 0xFF
                count++
            }
        }
        return sum.toFloat() / count
    }
}
