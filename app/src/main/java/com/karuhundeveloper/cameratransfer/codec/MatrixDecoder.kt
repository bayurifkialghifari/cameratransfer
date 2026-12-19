package com.karuhundeveloper.cameratransfer.codec

/**
 * End-to-end single-frame optical decoder:
 *   luminance plane -> FinderDetector -> DLT Homography -> ColorCalibrator ->
 *   bilinear cell sampling -> bit unpack -> RS de-interleave & decode -> CRC-32C gate.
 */
object MatrixDecoder {

    enum class RejectReason {
        NO_QUAD,
        LOW_CALIBRATION,
        RS_FAILED,
        CRC_FAILED,
    }

    sealed class DecodeOutcome {
        data class Success(
            val packet: MatrixPacket,
            val quad: FinderDetector.DetectedQuad,
            val calibrationConfidence: Float,
            val rsErrorsCorrected: Int,
        ) : DecodeOutcome()

        data class Rejected(
            val reason: RejectReason,
            val quad: FinderDetector.DetectedQuad? = null,
            val calibrationConfidence: Float = 0f,
        ) : DecodeOutcome()
    }

    /**
     * Decodes a single camera frame for the expected [profile].
     * Uses lazy [sampleRgb] closure so CameraX frames never allocate a full-frame ARGB Bitmap.
     */
    fun decodeFrame(
        luma: ByteArray,
        width: Int,
        height: Int,
        profile: TransferProfile,
        sampleRgb: (x: Float, y: Float, out: FloatArray) -> Unit,
    ): DecodeOutcome {
        val quad = FinderDetector.detect(luma, width, height, profile.gridSize)
            ?: return DecodeOutcome.Rejected(RejectReason.NO_QUAD)

        val cal = ColorCalibrator.calibrate(
            gridSize = profile.gridSize,
            colorCount = profile.colorCount,
            homography = quad.homography,
            sampleRgb = sampleRgb,
        )
        if (cal.confidence < 0.12f) {
            return DecodeOutcome.Rejected(
                reason = RejectReason.LOW_CALIBRATION,
                quad = quad,
                calibrationConfidence = cal.confidence,
            )
        }

        val outcome = decodeWithHomography(
            homography = quad.homography,
            calibrator = cal,
            profile = profile,
            sampleRgb = sampleRgb,
        )
        return when (outcome) {
            is RawDecodeResult.Ok -> DecodeOutcome.Success(
                packet = outcome.packet,
                quad = quad,
                calibrationConfidence = cal.confidence,
                rsErrorsCorrected = outcome.rsErrorsCorrected,
            )
            is RawDecodeResult.Fail -> DecodeOutcome.Rejected(
                reason = outcome.reason,
                quad = quad,
                calibrationConfidence = cal.confidence,
            )
        }
    }

    /** Decodes directly from a known [homography] and [calibrator] (useful for tests & fast re-sampling). */
    fun decodeWithHomography(
        homography: Homography,
        calibrator: ColorCalibrator,
        profile: TransferProfile,
        sampleRgb: (x: Float, y: Float, out: FloatArray) -> Unit,
    ): RawDecodeResult {
        val g = profile.gridSize
        val invG = 1f / g.toFloat()
        val bitsPerCell = profile.bitsPerCell
        val spec = MatrixLayout.specFor(g, profile.colorCount)
        val indices = spec.dataCellIndices

        val blockSizes = profile.rsDataBlockSizes
        val ecc = profile.rsEccPerBlock
        val codewordLens = IntArray(blockSizes.size) { blockSizes[it] + ecc }
        val totalCodewordBytes = codewordLens.sum()
        val maxCodewordLen = codewordLens.maxOrNull() ?: 0

        val interleaved = ByteArray(totalCodewordBytes)
        var bitBuf = 0
        var bitsInBuf = 0
        var outIdx = 0

        val pt = FloatArray(2)
        val rgb = FloatArray(3)
        // 5-point cross kernel averaged per cell center to suppress chroma subsampling & bleed.
        val sampleOffsets = floatArrayOf(
            0f, 0f,
            -0.16f, 0f,
            0.16f, 0f,
            0f, -0.16f,
            0f, 0.16f,
        )

        for (ci in indices.indices) {
            if (outIdx >= totalCodewordBytes && bitsInBuf < 8) break
            val cellIdx = indices[ci]
            val cx = cellIdx % g
            val cy = cellIdx / g

            var rSum = 0f
            var gSum = 0f
            var bSum = 0f
            for (k in 0 until 5) {
                val u = cx + 0.5f + sampleOffsets[k * 2]
                val v = cy + 0.5f + sampleOffsets[k * 2 + 1]
                homography.project(u, v, pt)
                sampleRgb(pt[0], pt[1], rgb)
                rSum += rgb[0]
                gSum += rgb[1]
                bSum += rgb[2]
            }
            val sym = calibrator.classify(
                r = rSum * 0.2f,
                g = gSum * 0.2f,
                b = bSum * 0.2f,
                uNorm = (cx + 0.5f) * invG,
                vNorm = (cy + 0.5f) * invG,
            )

            bitBuf = (bitBuf shl bitsPerCell) or sym
            bitsInBuf += bitsPerCell
            while (bitsInBuf >= 8 && outIdx < totalCodewordBytes) {
                bitsInBuf -= 8
                interleaved[outIdx++] = ((bitBuf ushr bitsInBuf) and 0xFF).toByte()
            }
        }

        // De-interleave back into individual RS codewords.
        val codewords = Array(blockSizes.size) { ByteArray(codewordLens[it]) }
        var readIdx = 0
        for (pos in 0 until maxCodewordLen) {
            for (blk in blockSizes.indices) {
                if (pos < codewordLens[blk]) {
                    codewords[blk][pos] = interleaved[readIdx++]
                }
            }
        }

        // Reed-Solomon decode every block.
        val assembled = ByteArray(profile.framePacketBytes)
        var dstOff = 0
        var totalErrors = 0
        for (blk in blockSizes.indices) {
            val res = ReedSolomon.decode(codewords[blk], ecc)
                ?: return RawDecodeResult.Fail(RejectReason.RS_FAILED)
            totalErrors += res.errorsCorrected
            System.arraycopy(res.data, 0, assembled, dstOff, res.data.size)
            dstOff += res.data.size
        }

        val packet = MatrixPacket.decode(assembled)
            ?: return RawDecodeResult.Fail(RejectReason.CRC_FAILED)
        return RawDecodeResult.Ok(packet, totalErrors)
    }

    sealed class RawDecodeResult {
        data class Ok(val packet: MatrixPacket, val rsErrorsCorrected: Int) : RawDecodeResult()
        data class Fail(val reason: RejectReason) : RawDecodeResult()
    }
}
