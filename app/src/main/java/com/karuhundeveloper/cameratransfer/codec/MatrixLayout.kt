package com.karuhundeveloper.cameratransfer.codec

import java.util.concurrent.ConcurrentHashMap

/**
 * Single source of truth defining every cell role inside an AirGapStream optical matrix.
 *
 * Layout inside a [gridSize] x [gridSize] cell grid (framed externally by a 2-cell quiet zone):
 * - 4 corner 7x7 finder squares separated from data by a 1-cell white separator (8x8 reserved)
 *   - Top-Left finder carries an asymmetric white notch/ring in its bottom-right inner cell so
 *     the decoder unambiguously resolves 0°/90°/180°/270° rotation.
 * - Color calibration swatches repeated along all 4 outer strips between finders (used for
 *   per-frame AWB & bilinear glare compensation).
 * - Remaining interior cells are deterministically pseudo-randomly interleaved data cells.
 */
object MatrixLayout {
    const val FINDER_SIZE = 7
    const val FINDER_RESERVE = 8 // 7x7 finder + 1-cell white separator
    const val QUIET_ZONE_CELLS = 2

    data class CalibPatch(
        val x: Int,
        val y: Int,
        val colorIndex: Int,
        val edge: Int, // 0=top, 1=right, 2=bottom, 3=left
    )

    data class GridSpec(
        val gridSize: Int,
        val colorCount: Int,
        val dataCellIndices: IntArray, // packed y * gridSize + x in interleaved order
        val calibrationPatches: List<CalibPatch>,
    ) {
        val dataCount: Int get() = dataCellIndices.size
    }

    private val specCache = ConcurrentHashMap<Long, GridSpec>()

    fun specFor(gridSize: Int, colorCount: Int): GridSpec {
        val key = (gridSize.toLong() shl 16) xor colorCount.toLong()
        return specCache.getOrPut(key) { buildSpec(gridSize, colorCount) }
    }

    fun dataCellCount(gridSize: Int): Int {
        var count = 0
        for (y in 0 until gridSize) {
            for (x in 0 until gridSize) {
                if (!isReserved(x, y, gridSize)) count++
            }
        }
        return count
    }

    private fun isCornerReserve(x: Int, y: Int, g: Int): Boolean {
        val tl = x < FINDER_RESERVE && y < FINDER_RESERVE
        val tr = x >= g - FINDER_RESERVE && y < FINDER_RESERVE
        val bl = x < FINDER_RESERVE && y >= g - FINDER_RESERVE
        val br = x >= g - FINDER_RESERVE && y >= g - FINDER_RESERVE
        return tl || tr || bl || br
    }

    /** Outer 2-cell ring between finders holds calibration swatches (outer row) + quiet divider (inner row). */
    private fun isCalibrationBorder(x: Int, y: Int, g: Int): Boolean {
        val onTop = y in 0..1 && x in FINDER_RESERVE until (g - FINDER_RESERVE)
        val onBottom = y in (g - 2) until g && x in FINDER_RESERVE until (g - FINDER_RESERVE)
        val onLeft = x in 0..1 && y in FINDER_RESERVE until (g - FINDER_RESERVE)
        val onRight = x in (g - 2) until g && y in FINDER_RESERVE until (g - FINDER_RESERVE)
        return onTop || onBottom || onLeft || onRight
    }

    private fun isReserved(x: Int, y: Int, g: Int): Boolean =
        isCornerReserve(x, y, g) || isCalibrationBorder(x, y, g)

    private fun buildSpec(gridSize: Int, colorCount: Int): GridSpec {
        val patches = ArrayList<CalibPatch>()
        val start = FINDER_RESERVE
        val end = gridSize - FINDER_RESERVE
        val span = end - start

        // Outer border row (row 0 / col 0 / row g-1 / col g-1) carries repeated palette swatches;
        // row 1 / col 1 / row g-2 / col g-2 stays white to stop chroma bleed into data cells.
        for (i in 0 until span) {
            val c = i % colorCount
            patches.add(CalibPatch(start + i, 0, c, edge = 0))
            patches.add(CalibPatch(gridSize - 1, start + i, c, edge = 1))
            patches.add(CalibPatch(start + i, gridSize - 1, c, edge = 2))
            patches.add(CalibPatch(0, start + i, c, edge = 3))
        }

        val rawData = ArrayList<Int>(gridSize * gridSize)
        for (y in 0 until gridSize) {
            for (x in 0 until gridSize) {
                if (!isReserved(x, y, gridSize)) {
                    rawData.add(y * gridSize + x)
                }
            }
        }

        // Deterministic Fisher-Yates interleaving scatters burst glare/reflection errors evenly
        // across all Reed-Solomon blocks inside the frame.
        val arr = rawData.toIntArray()
        val rng = RobustSoliton.Prng((gridSize.toLong() * -0x61c8864680b583ebL) xor 0xC1AB4E20L)
        for (i in arr.size - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = arr[i]
            arr[i] = arr[j]
            arr[j] = tmp
        }

        return GridSpec(
            gridSize = gridSize,
            colorCount = colorCount,
            dataCellIndices = arr,
            calibrationPatches = patches,
        )
    }

    /** Renders the 4 corner finder patterns + white separator + calibration patches onto [argb]. */
    fun paintStaticChrome(argb: IntArray, gridSize: Int, colorCount: Int) {
        val palette = ColorPalette.forCount(colorCount)
        argb.fill(ColorPalette.QUIET_WHITE)

        // Draw 4 identical 7x7 1:1:3:1:1 finder squares.
        drawFinder(argb, gridSize, 0, 0, isTopLeft = true)
        drawFinder(argb, gridSize, gridSize - FINDER_SIZE, 0, isTopLeft = false)
        drawFinder(argb, gridSize, 0, gridSize - FINDER_SIZE, isTopLeft = false)
        drawFinder(argb, gridSize, gridSize - FINDER_SIZE, gridSize - FINDER_SIZE, isTopLeft = false)

        // Draw color calibration swatches around all 4 outer strips.
        val spec = specFor(gridSize, colorCount)
        for (p in spec.calibrationPatches) {
            argb[p.y * gridSize + p.x] = palette[p.colorIndex]
        }
    }

    private fun drawFinder(argb: IntArray, g: Int, ox: Int, oy: Int, isTopLeft: Boolean) {
        for (dy in 0 until FINDER_SIZE) {
            for (dx in 0 until FINDER_SIZE) {
                val border = dx == 0 || dx == FINDER_SIZE - 1 || dy == 0 || dy == FINDER_SIZE - 1
                val center = dx in 2..4 && dy in 2..4
                val color = when {
                    border || center -> ColorPalette.FINDER_DARK
                    else -> ColorPalette.FINDER_LIGHT
                }
                argb[(oy + dy) * g + (ox + dx)] = color
            }
        }
        // Orientation cue: set the outer white-separator corner cell (7, 7) diagonally inside TL
        // to dark while TR/BL/BR keep (7,7) white — gives an unambiguous, high-contrast rotation
        // signature that never disturbs the 1:1:3:1:1 finder scanlines.
        if (isTopLeft) {
            argb[(FINDER_SIZE) * g + (FINDER_SIZE)] = ColorPalette.ORIENTATION_MARKER
        }
    }

    /** Normalized center coordinates (u, v) in [0, gridSize] for the 4 finder centers. */
    fun finderCenters(gridSize: Int): Array<FloatArray> {
        val c0 = FINDER_SIZE * 0.5f
        val c1 = gridSize - FINDER_SIZE * 0.5f
        return arrayOf(
            floatArrayOf(c0, c0), // TL
            floatArrayOf(c1, c0), // TR
            floatArrayOf(c1, c1), // BR
            floatArrayOf(c0, c1), // BL
        )
    }
}
