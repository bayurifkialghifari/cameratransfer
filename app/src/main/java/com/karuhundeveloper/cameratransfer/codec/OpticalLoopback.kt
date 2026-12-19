package com.karuhundeveloper.cameratransfer.codec

import java.util.Random
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * In-memory end-to-end optical simulator verifying the exact production pipeline:
 *   PayloadEnvelope -> FountainEncoder -> MatrixEncoder ->
 *   [synthetic perspective warp + warm AWB tint + glare blob + noise + frame drops] ->
 *   MatrixDecoder (FinderDetector + Homography + ColorCalibrator + RS + CRC-32C) ->
 *   FountainDecoder -> PayloadEnvelope SHA-256 verification.
 */
object OpticalLoopback {

    data class LoopbackConfig(
        val profile: TransferProfile = TransferProfile.BALANCED,
        val payloadBytes: Int = 2_048,
        val dropProbability: Float = 0.35f,
        val noiseStdDev: Float = 6.0f,
        val glareStrength: Float = 0.25f,
        val warmTint: Boolean = true,
        val perspectiveSkewPx: Float = 18f,
        val seed: Long = 20261219L,
    )

    data class LoopbackReport(
        val success: Boolean,
        val profile: TransferProfile,
        val fileName: String,
        val payloadBytes: Int,
        val envelopeBytes: Int,
        val sourceBlocks: Int,
        val framesGenerated: Int,
        val framesDropped: Int,
        val framesRejected: Int,
        val framesAccepted: Int,
        val rsErrorsCorrected: Int,
        val overheadPercent: Float,
        val avgCalibrationScore: Float,
        val sha256Short: String,
        val hashVerified: Boolean,
        val elapsedMs: Long,
        val errorMessage: String? = null,
    )

    fun run(config: LoopbackConfig = LoopbackConfig()): LoopbackReport {
        val startNs = System.nanoTime()
        val rng = Random(config.seed)
        val fileName = "loopback_probe.bin"

        // Deterministic binary payload (non-trivial entropy mix so Deflate leaves real bytes).
        val raw = ByteArray(config.payloadBytes) { i ->
            val mix = ((i * 73) xor (i ushr 2) xor rng.nextInt(256)) and 0xFF
            mix.toByte()
        }
        val packed = PayloadEnvelope.pack(
            fileName = fileName,
            mimeType = "application/octet-stream",
            rawBytes = raw,
            compress = false,
        )

        val encoder = FountainEncoder(packed.envelopeBytes, config.profile)
        val decoder = FountainDecoder()

        val imgSize = 520
        val cellPx = 8f
        val matrixPx = config.profile.gridSize * cellPx
        val margin = (imgSize - matrixPx) * 0.5f
        val skew = config.perspectiveSkewPx

        // Fixed synthetic camera quad with realistic trapezoidal tilt.
        val idealOuter = arrayOf(
            floatArrayOf(0f, 0f),
            floatArrayOf(config.profile.gridSize.toFloat(), 0f),
            floatArrayOf(config.profile.gridSize.toFloat(), config.profile.gridSize.toFloat()),
            floatArrayOf(0f, config.profile.gridSize.toFloat()),
        )
        val cameraQuad = arrayOf(
            floatArrayOf(margin + skew * 0.6f, margin + skew * 0.25f),
            floatArrayOf(margin + matrixPx - skew * 0.45f, margin + skew * 0.55f),
            floatArrayOf(margin + matrixPx + skew * 0.35f, margin + matrixPx - skew * 0.2f),
            floatArrayOf(margin - skew * 0.5f, margin + matrixPx - skew * 0.35f),
        )
        // Inverse homography: image pixel -> grid coordinate (for fast synthetic rendering).
        val imgToGrid = Homography.fromQuad(cameraQuad, idealOuter)
            ?: error("Synthetic loopback quad is degenerate")

        val rgbImage = IntArray(imgSize * imgSize)
        val lumaImage = ByteArray(imgSize * imgSize)
        val tmpPt = FloatArray(2)

        var framesGenerated = 0
        var framesDropped = 0
        var framesRejected = 0
        var framesAccepted = 0
        var rsErrors = 0
        var calSum = 0f
        var calCount = 0

        val maxFrames = maxOf(60, encoder.sourceBlocks * 5)
        while (!decoder.isComplete && framesGenerated < maxFrames) {
            val packet = encoder.nextPacket()
            framesGenerated++

            // Simulate random dropped camera frames (hand shake, rolling shutter, blink).
            if (rng.nextFloat() < config.dropProbability) {
                framesDropped++
                continue
            }

            val frame = MatrixEncoder.encode(packet, config.profile)
            renderSyntheticCameraFrame(
                frame = frame,
                imgSize = imgSize,
                imgToGrid = imgToGrid,
                rgbOut = rgbImage,
                lumaOut = lumaImage,
                tmpPt = tmpPt,
                noiseStdDev = config.noiseStdDev,
                glareStrength = config.glareStrength,
                warmTint = config.warmTint,
                rng = rng,
            )

            val sampler: (Float, Float, FloatArray) -> Unit = { x, y, out ->
                val xi = x.roundToInt().coerceIn(0, imgSize - 1)
                val yi = y.roundToInt().coerceIn(0, imgSize - 1)
                val argb = rgbImage[yi * imgSize + xi]
                out[0] = ((argb ushr 16) and 0xFF).toFloat()
                out[1] = ((argb ushr 8) and 0xFF).toFloat()
                out[2] = (argb and 0xFF).toFloat()
            }

            when (val res = MatrixDecoder.decodeFrame(lumaImage, imgSize, imgSize, config.profile, sampler)) {
                is MatrixDecoder.DecodeOutcome.Success -> {
                    framesAccepted++
                    rsErrors += res.rsErrorsCorrected
                    calSum += res.calibrationConfidence
                    calCount++
                    decoder.ingest(res.packet)
                }
                is MatrixDecoder.DecodeOutcome.Rejected -> {
                    framesRejected++
                    if (res.calibrationConfidence > 0f) {
                        calSum += res.calibrationConfidence
                        calCount++
                    }
                }
            }
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val reconstructed = decoder.reconstructedBytes()
        if (reconstructed == null) {
            return LoopbackReport(
                success = false,
                profile = config.profile,
                fileName = fileName,
                payloadBytes = raw.size,
                envelopeBytes = packed.envelopeBytes.size,
                sourceBlocks = encoder.sourceBlocks,
                framesGenerated = framesGenerated,
                framesDropped = framesDropped,
                framesRejected = framesRejected,
                framesAccepted = framesAccepted,
                rsErrorsCorrected = rsErrors,
                overheadPercent = decoder.progress().overheadRatio * 100f,
                avgCalibrationScore = if (calCount > 0) calSum / calCount else 0f,
                sha256Short = packed.sha256.joinToString("") { "%02x".format(it) }.take(12).uppercase(),
                hashVerified = false,
                elapsedMs = elapsedMs,
                errorMessage = "Incomplete after $framesGenerated frames (${decoder.rank}/${encoder.sourceBlocks})",
            )
        }

        val unpacked = PayloadEnvelope.unpack(reconstructed)
        val ok = unpacked is PayloadEnvelope.UnpackResult.Success &&
            unpacked.data.payload.contentEquals(raw)
        val shortHash = packed.sha256.joinToString("") { "%02x".format(it) }.take(12).uppercase()
        return LoopbackReport(
            success = ok,
            profile = config.profile,
            fileName = fileName,
            payloadBytes = raw.size,
            envelopeBytes = packed.envelopeBytes.size,
            sourceBlocks = encoder.sourceBlocks,
            framesGenerated = framesGenerated,
            framesDropped = framesDropped,
            framesRejected = framesRejected,
            framesAccepted = framesAccepted,
            rsErrorsCorrected = rsErrors,
            overheadPercent = decoder.progress().overheadRatio * 100f,
            avgCalibrationScore = if (calCount > 0) calSum / calCount else 0f,
            sha256Short = shortHash,
            hashVerified = ok,
            elapsedMs = elapsedMs,
            errorMessage = if (ok) null else "Payload verification failed",
        )
    }

    /** Renders [frame] with perspective warp, ambient tint, glare spot, and Gaussian sensor noise. */
    fun renderSyntheticCameraFrame(
        frame: MatrixFrame,
        imgSize: Int,
        imgToGrid: Homography,
        rgbOut: IntArray,
        lumaOut: ByteArray,
        tmpPt: FloatArray,
        noiseStdDev: Float,
        glareStrength: Float,
        warmTint: Boolean,
        rng: Random,
    ) {
        val g = frame.gridSize
        val cells = frame.cellsArgb
        val qz = MatrixLayout.QUIET_ZONE_CELLS.toFloat()
        val rGain = if (warmTint) 1.10f else 1.0f
        val gGain = if (warmTint) 1.01f else 1.0f
        val bGain = if (warmTint) 0.84f else 1.0f
        val glareCx = imgSize * 0.32f
        val glareCy = imgSize * 0.28f
        val glareRadius = imgSize * 0.22f

        for (y in 0 until imgSize) {
            val rowOff = y * imgSize
            for (x in 0 until imgSize) {
                imgToGrid.project(x + 0.5f, y + 0.5f, tmpPt)
                val u = tmpPt[0]
                val v = tmpPt[1]

                val baseArgb = when {
                    u >= 0f && u < g && v >= 0f && v < g -> {
                        cells[v.toInt() * g + u.toInt()]
                    }
                    u >= -qz && u < g + qz && v >= -qz && v < g + qz -> {
                        ColorPalette.QUIET_WHITE
                    }
                    else -> 0xFF1F2430.toInt() // Dark desk / phone bezel around the screen
                }

                // Spatial lighting gradient (brighter top-left, dimmer bottom-right)
                val grad = 1.06f - 0.16f * ((x + y).toFloat() / (imgSize * 2f))
                val dist = hypot(x - glareCx, y - glareCy)
                val glare = if (glareStrength > 0f) {
                    (glareStrength * 255f * exp(-(dist * dist) / (2f * glareRadius * glareRadius))).toFloat()
                } else {
                    0f
                }
                val noise = if (noiseStdDev > 0f) (rng.nextGaussian() * noiseStdDev).toFloat() else 0f

                val r = (ColorPalette.red(baseArgb) * grad * rGain + glare + noise).roundToInt().coerceIn(0, 255)
                val gr = (ColorPalette.green(baseArgb) * grad * gGain + glare + noise).roundToInt().coerceIn(0, 255)
                val b = (ColorPalette.blue(baseArgb) * grad * bGain + glare + noise).roundToInt().coerceIn(0, 255)

                rgbOut[rowOff + x] = ColorPalette.packRgb(r, gr, b)
                val luma = (0.299f * r + 0.587f * gr + 0.114f * b).roundToInt().coerceIn(0, 255)
                lumaOut[rowOff + x] = luma.toByte()
            }
        }
    }
}
