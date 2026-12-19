package com.karuhundeveloper.cameratransfer.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.karuhundeveloper.cameratransfer.codec.FountainDecoder
import com.karuhundeveloper.cameratransfer.codec.MatrixDecoder
import com.karuhundeveloper.cameratransfer.codec.PayloadEnvelope
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import com.karuhundeveloper.cameratransfer.core.AppState
import com.karuhundeveloper.cameratransfer.core.RxUiSnapshot
import com.karuhundeveloper.cameratransfer.core.TransferDirection
import com.karuhundeveloper.cameratransfer.core.TransferLog

/**
 * Real-time CameraX frame analyzer running the full AirGapStream decoder pipeline on a single
 * dedicated worker thread (STRATEGY_KEEP_ONLY_LATEST).
 */
class OpticalFrameAnalyzer(
    @Volatile var profile: TransferProfile,
    private val onCompleted: (PayloadEnvelope.Metadata) -> Unit,
) : ImageAnalysis.Analyzer {

    private val sampler = YuvFrameSampler()
    private val decoder = FountainDecoder()

    private var startTimeNs = 0L
    private var fpsWindowStartNs = 0L
    private var fpsWindowFrames = 0
    private var currentFps = 0f

    private var totalSeen = 0
    private var acceptedFrames = 0
    private var rsErrors = 0
    private var noQuadDrops = 0
    private var calDrops = 0
    private var rsDrops = 0
    private var crcDrops = 0
    private var calSum = 0f
    private var calCount = 0
    private var completedDispatched = false
    private var loggedCompletion = false
    private var lastPublishNs = 0L

    fun resetSession() {
        decoder.reset()
        startTimeNs = 0L
        fpsWindowStartNs = 0L
        fpsWindowFrames = 0
        currentFps = 0f
        totalSeen = 0
        acceptedFrames = 0
        rsErrors = 0
        noQuadDrops = 0
        calDrops = 0
        rsDrops = 0
        crcDrops = 0
        calSum = 0f
        calCount = 0
        completedDispatched = false
        loggedCompletion = false
        lastPublishNs = 0L
        AppState.updateRx(RxUiSnapshot(active = true))
    }

    override fun analyze(image: ImageProxy) {
        try {
            if (completedDispatched) return
            val now = System.nanoTime()
            if (startTimeNs == 0L) {
                startTimeNs = now
                fpsWindowStartNs = now
            }

            if (!sampler.load(image, maxDim = 640)) return

            totalSeen++
            fpsWindowFrames++
            val fpsElapsed = now - fpsWindowStartNs
            if (fpsElapsed >= 500_000_000L) {
                currentFps = (fpsWindowFrames * 1_000_000_000f) / fpsElapsed.toFloat()
                fpsWindowFrames = 0
                fpsWindowStartNs = now
            }

            val outcome = MatrixDecoder.decodeFrame(
                luma = sampler.luma,
                width = sampler.width,
                height = sampler.height,
                profile = profile,
                sampleRgb = sampler::sampleRgb,
            )

            var locked = false
            var quadNorm: FloatArray? = null
            var calConf = 0f

            when (outcome) {
                is MatrixDecoder.DecodeOutcome.Success -> {
                    locked = true
                    acceptedFrames++
                    rsErrors += outcome.rsErrorsCorrected
                    calConf = outcome.calibrationConfidence
                    calSum += calConf
                    calCount++
                    quadNorm = normalizeCorners(outcome.quad.outerCorners, sampler.width, sampler.height)
                    decoder.ingest(outcome.packet)
                }
                is MatrixDecoder.DecodeOutcome.Rejected -> {
                    calConf = outcome.calibrationConfidence
                    if (calConf > 0f) {
                        calSum += calConf
                        calCount++
                    }
                    when (outcome.reason) {
                        MatrixDecoder.RejectReason.NO_QUAD -> noQuadDrops++
                        MatrixDecoder.RejectReason.LOW_CALIBRATION -> {
                            calDrops++
                            outcome.quad?.let {
                                locked = true
                                quadNorm = normalizeCorners(it.outerCorners, sampler.width, sampler.height)
                            }
                        }
                        MatrixDecoder.RejectReason.RS_FAILED -> {
                            rsDrops++
                            outcome.quad?.let {
                                locked = true
                                quadNorm = normalizeCorners(it.outerCorners, sampler.width, sampler.height)
                            }
                        }
                        MatrixDecoder.RejectReason.CRC_FAILED -> {
                            crcDrops++
                            outcome.quad?.let {
                                locked = true
                                quadNorm = normalizeCorners(it.outerCorners, sampler.width, sampler.height)
                            }
                        }
                    }
                }
            }

            val isDone = decoder.isComplete
            val shouldPublish = isDone || locked || (now - lastPublishNs) >= 60_000_000L
            if (shouldPublish) {
                lastPublishNs = now
                val progress = if (decoder.sourceBlocks > 0) decoder.progress() else null
                val elapsedSec = (now - startTimeNs) / 1_000_000_000f
                val envBytes = if (isDone) decoder.reconstructedBytes() else null
                val meta = envBytes?.let { PayloadEnvelope.inspect(it) }

                AppState.updateRx(
                    RxUiSnapshot(
                        active = true,
                        locked = locked,
                        decodeFps = currentFps,
                        totalFramesSeen = totalSeen,
                        acceptedFrames = acceptedFrames,
                        rsErrorsCorrected = rsErrors,
                        noQuadDrops = noQuadDrops,
                        calibrationDrops = calDrops,
                        rsDrops = rsDrops,
                        crcDrops = crcDrops,
                        calibrationConfidence = calConf,
                        quadNormalized = quadNorm,
                        progress = progress,
                        elapsedSec = elapsedSec,
                        completedEnvelope = envBytes,
                        completedMeta = meta,
                    ),
                )

                if (isDone && envBytes != null && meta != null && !completedDispatched) {
                    completedDispatched = true
                    if (!loggedCompletion) {
                        loggedCompletion = true
                        TransferLog.record(
                            direction = TransferDirection.RX,
                            fileName = meta.fileName,
                            payloadBytes = meta.originalSize,
                            sourceBlocks = decoder.sourceBlocks,
                            profile = profile,
                            framesSeen = totalSeen,
                            framesDropped = noQuadDrops + calDrops + rsDrops + crcDrops,
                            rsErrorsCorrected = rsErrors,
                            overheadPercent = (progress?.overheadRatio ?: 0f) * 100f,
                            avgCalibration = if (calCount > 0) calSum / calCount else null,
                            elapsedMs = (elapsedSec * 1000f).toLong(),
                            sha256Short = meta.shortHash,
                            encrypted = meta.encrypted,
                            compressed = meta.compressed,
                            verified = !meta.encrypted,
                        )
                        AppState.refreshHistory()
                    }
                    onCompleted(meta)
                }
            }
        } finally {
            image.close()
        }
    }

    private fun normalizeCorners(corners: Array<FloatArray>, w: Int, h: Int): FloatArray {
        val invW = 1f / w.toFloat()
        val invH = 1f / h.toFloat()
        return FloatArray(8) { i ->
            val pt = corners[i ushr 1]
            if ((i and 1) == 0) pt[0] * invW else pt[1] * invH
        }
    }
}
