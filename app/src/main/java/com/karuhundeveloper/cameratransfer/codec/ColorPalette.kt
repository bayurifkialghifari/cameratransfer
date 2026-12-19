package com.karuhundeveloper.cameratransfer.codec

import kotlin.math.sqrt

/**
 * Calibrated color palettes designed for high chromaticity separation across OLED/LCD displays
 * and mobile camera YUV 4:2:0 auto-white-balance pipelines.
 */
object ColorPalette {
    // 4-color (2 bits/cell) palette: Black, Cyan, Magenta, Yellow — avoids clipping pure white
    // while keeping strong Cb/Cr chromatic distance even under harsh warm/cool ambient lighting.
    val PALETTE_4 = intArrayOf(
        0xFF101218.toInt(), // 0: Deep charcoal black
        0xFF00D2F2.toInt(), // 1: Electric cyan
        0xFFEC2B9C.toInt(), // 2: Vivid magenta
        0xFFF2DE00.toInt(), // 3: Calibrated yellow
    )

    // 8-color (3 bits/cell) palette for Turbo mode: slightly inset RGB cube corners to prevent
    // camera auto-exposure clipping.
    val PALETTE_8 = intArrayOf(
        0xFF12141A.toInt(), // 0: Black
        0xFF1E4DF2.toInt(), // 1: Blue
        0xFF16CC56.toInt(), // 2: Green
        0xFF00D6F0.toInt(), // 3: Cyan
        0xFFEA283A.toInt(), // 4: Red
        0xFFEA2AC2.toInt(), // 5: Magenta
        0xFFF2DE00.toInt(), // 6: Yellow
        0xFFF2F5FA.toInt(), // 7: Off-white
    )

    val QUIET_WHITE = 0xFFF8FAFC.toInt()
    val FINDER_DARK = 0xFF0A0C12.toInt()
    val FINDER_LIGHT = 0xFFF8FAFC.toInt()
    // Subtle indigo dot inside the top-left finder center to distinguish 0/90/180/270 deg cleanly
    // while still reading strongly dark vs. white on luminance scans.
    val ORIENTATION_MARKER = 0xFF283068.toInt()

    fun forCount(colorCount: Int): IntArray = when (colorCount) {
        4 -> PALETTE_4
        8 -> PALETTE_8
        else -> throw IllegalArgumentException("Unsupported color count: $colorCount")
    }

    fun red(argb: Int): Int = (argb ushr 16) and 0xFF
    fun green(argb: Int): Int = (argb ushr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF

    fun packRgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r.coerceIn(0, 255)) shl 16) or
            ((g.coerceIn(0, 255)) shl 8) or (b.coerceIn(0, 255))

    /**
     * Converts RGB [0..255] to weighted YCbCr triple for illumination-resilient matching.
     * Chroma channels (Cb, Cr) are weighted higher than luma (Y) so brightness variations and
     * gentle screen glare affect classification far less.
     */
    fun rgbToWeightedYCbCr(r: Float, g: Float, b: Float, out: FloatArray, offset: Int = 0) {
        val y = 0.299f * r + 0.587f * g + 0.114f * b
        val cb = -0.168736f * r - 0.331264f * g + 0.5f * b + 128f
        val cr = 0.5f * r - 0.418688f * g - 0.081312f * b + 128f
        out[offset] = y * 0.65f
        out[offset + 1] = cb * 1.35f
        out[offset + 2] = cr * 1.35f
    }

    /** Perceptual squared distance in weighted YCbCr space. */
    fun colorDistSq(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float {
        val y1 = (0.299f * r1 + 0.587f * g1 + 0.114f * b1) * 0.65f
        val cb1 = (-0.168736f * r1 - 0.331264f * g1 + 0.5f * b1) * 1.35f
        val cr1 = (0.5f * r1 - 0.418688f * g1 - 0.081312f * b1) * 1.35f

        val y2 = (0.299f * r2 + 0.587f * g2 + 0.114f * b2) * 0.65f
        val cb2 = (-0.168736f * r2 - 0.331264f * g2 + 0.5f * b2) * 1.35f
        val cr2 = (0.5f * r2 - 0.418688f * g2 - 0.081312f * b2) * 1.35f

        val dy = y1 - y2
        val dcb = cb1 - cb2
        val dcr = cr1 - cr2
        return dy * dy + dcb * dcb + dcr * dcr
    }

    fun colorDist(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float =
        sqrt(colorDistSq(r1, g1, b1, r2, g2, b2))
}
