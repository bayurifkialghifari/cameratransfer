package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorCalibratorTest {

    @Test
    fun calibratesWarmTintAndGradientFor4And8Colors() {
        for (profile in listOf(TransferProfile.ROBUST, TransferProfile.TURBO)) {
            val g = profile.gridSize
            val cells = IntArray(g * g)
            MatrixLayout.paintStaticChrome(cells, g, profile.colorCount)

            val h = Homography.fromQuad(
                arrayOf(
                    floatArrayOf(0f, 0f),
                    floatArrayOf(g.toFloat(), 0f),
                    floatArrayOf(g.toFloat(), g.toFloat()),
                    floatArrayOf(0f, g.toFloat()),
                ),
                arrayOf(
                    floatArrayOf(0f, 0f),
                    floatArrayOf(g.toFloat(), 0f),
                    floatArrayOf(g.toFloat(), g.toFloat()),
                    floatArrayOf(0f, g.toFloat()),
                ),
            )!!

            // Simulate strong warm tungsten shift + horizontal brightness gradient.
            val sample: (Float, Float, FloatArray) -> Unit = { x, y, out ->
                val xi = x.toInt().coerceIn(0, g - 1)
                val yi = y.toInt().coerceIn(0, g - 1)
                val argb = cells[yi * g + xi]
                val grad = 1.10f - 0.28f * (x / g)
                out[0] = (ColorPalette.red(argb) * grad * 1.14f).coerceIn(0f, 255f)
                out[1] = (ColorPalette.green(argb) * grad * 1.00f).coerceIn(0f, 255f)
                out[2] = (ColorPalette.blue(argb) * grad * 0.78f).coerceIn(0f, 255f)
            }

            val cal = ColorCalibrator.calibrate(g, profile.colorCount, h, sample)
            assertTrue("Low cal confidence ${cal.confidence} for $profile", cal.confidence > 0.45f)

            val palette = ColorPalette.forCount(profile.colorCount)
            val testRgb = FloatArray(3)
            for (u in listOf(0.15f, 0.5f, 0.85f)) {
                val grad = 1.10f - 0.28f * u
                for (c in palette.indices) {
                    testRgb[0] = (ColorPalette.red(palette[c]) * grad * 1.14f).coerceIn(0f, 255f)
                    testRgb[1] = (ColorPalette.green(palette[c]) * grad * 1.00f).coerceIn(0f, 255f)
                    testRgb[2] = (ColorPalette.blue(palette[c]) * grad * 0.78f).coerceIn(0f, 255f)
                    val got = cal.classify(testRgb[0], testRgb[1], testRgb[2], u, 0.5f)
                    assertEquals("Mismatch for $profile color=$c at u=$u", c, got)
                }
            }
        }
    }
}
