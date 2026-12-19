package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.roundToInt

class MatrixRoundTripTest {

    @Test
    fun roundTripsAllProfilesWithPerspectiveAndNoise() {
        val rng = Random(777)
        for (profile in TransferProfile.entries) {
            val payload = ByteArray(1_500).also { rng.nextBytes(it) }
            val encoder = FountainEncoder(payload, profile)
            val packet = encoder.nextPacket()
            val frame = MatrixEncoder.encode(packet, profile)

            val imgSize = 520
            val cellPx = 8f
            val matPx = profile.gridSize * cellPx
            val margin = (imgSize - matPx) * 0.5f
            val idealOuter = arrayOf(
                floatArrayOf(0f, 0f),
                floatArrayOf(profile.gridSize.toFloat(), 0f),
                floatArrayOf(profile.gridSize.toFloat(), profile.gridSize.toFloat()),
                floatArrayOf(0f, profile.gridSize.toFloat()),
            )
            val skewedQuad = arrayOf(
                floatArrayOf(margin + 12f, margin + 8f),
                floatArrayOf(margin + matPx - 10f, margin + 16f),
                floatArrayOf(margin + matPx + 10f, margin + matPx - 6f),
                floatArrayOf(margin - 14f, margin + matPx - 10f),
            )
            val imgToGrid = Homography.fromQuad(skewedQuad, idealOuter)!!

            val rgb = IntArray(imgSize * imgSize)
            val luma = ByteArray(imgSize * imgSize)
            OpticalLoopback.renderSyntheticCameraFrame(
                frame = frame,
                imgSize = imgSize,
                imgToGrid = imgToGrid,
                rgbOut = rgb,
                lumaOut = luma,
                tmpPt = FloatArray(2),
                noiseStdDev = 5.0f,
                glareStrength = 0.20f,
                warmTint = true,
                rng = rng,
            )

            val sampler: (Float, Float, FloatArray) -> Unit = { x, y, out ->
                val xi = x.roundToInt().coerceIn(0, imgSize - 1)
                val yi = y.roundToInt().coerceIn(0, imgSize - 1)
                val argb = rgb[yi * imgSize + xi]
                out[0] = ((argb ushr 16) and 0xFF).toFloat()
                out[1] = ((argb ushr 8) and 0xFF).toFloat()
                out[2] = (argb and 0xFF).toFloat()
            }

            val res = MatrixDecoder.decodeFrame(luma, imgSize, imgSize, profile, sampler)
            assertTrue("Expected success for $profile, got $res", res is MatrixDecoder.DecodeOutcome.Success)
            val ok = res as MatrixDecoder.DecodeOutcome.Success
            assertEquals(packet, ok.packet)
        }
    }

    @Test
    fun resolvesAllFour90DegreeRotations() {
        val profile = TransferProfile.ROBUST
        val encoder = FountainEncoder(ByteArray(900) { (it * 13).toByte() }, profile)
        val packet = encoder.nextPacket()
        val frame = MatrixEncoder.encode(packet, profile)

        val g = profile.gridSize.toFloat()
        val idealOuter = arrayOf(
            floatArrayOf(0f, 0f),
            floatArrayOf(g, 0f),
            floatArrayOf(g, g),
            floatArrayOf(0f, g),
        )
        val imgSize = 420
        val lo = 60f
        val hi = 360f
        val baseCorners = arrayOf(
            floatArrayOf(lo, lo),
            floatArrayOf(hi, lo),
            floatArrayOf(hi, hi),
            floatArrayOf(lo, hi),
        )
        val rng = Random(99)

        for (rot in 0 until 4) {
            val rotatedQuad = Array(4) { i -> baseCorners[(i + rot) % 4] }
            val imgToGrid = Homography.fromQuad(rotatedQuad, idealOuter)!!
            val rgb = IntArray(imgSize * imgSize)
            val luma = ByteArray(imgSize * imgSize)
            OpticalLoopback.renderSyntheticCameraFrame(
                frame = frame,
                imgSize = imgSize,
                imgToGrid = imgToGrid,
                rgbOut = rgb,
                lumaOut = luma,
                tmpPt = FloatArray(2),
                noiseStdDev = 2f,
                glareStrength = 0f,
                warmTint = false,
                rng = rng,
            )
            val sampler: (Float, Float, FloatArray) -> Unit = { x, y, out ->
                val xi = x.roundToInt().coerceIn(0, imgSize - 1)
                val yi = y.roundToInt().coerceIn(0, imgSize - 1)
                val argb = rgb[yi * imgSize + xi]
                out[0] = ((argb ushr 16) and 0xFF).toFloat()
                out[1] = ((argb ushr 8) and 0xFF).toFloat()
                out[2] = (argb and 0xFF).toFloat()
            }
            val res = MatrixDecoder.decodeFrame(luma, imgSize, imgSize, profile, sampler)
            assertTrue("Rotation ${rot * 90}° failed: $res", res is MatrixDecoder.DecodeOutcome.Success)
            assertEquals(packet, (res as MatrixDecoder.DecodeOutcome.Success).packet)
        }
    }
}
