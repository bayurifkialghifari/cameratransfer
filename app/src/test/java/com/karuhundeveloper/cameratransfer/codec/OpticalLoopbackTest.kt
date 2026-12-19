package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertTrue
import org.junit.Test

class OpticalLoopbackTest {

    @Test
    fun endToEndLoopbackSurvives35PercentDropsGlareAndTint() {
        val report = OpticalLoopback.run(
            OpticalLoopback.LoopbackConfig(
                profile = TransferProfile.BALANCED,
                payloadBytes = 2_400,
                dropProbability = 0.35f,
                noiseStdDev = 6.0f,
                glareStrength = 0.25f,
                warmTint = true,
                perspectiveSkewPx = 18f,
            ),
        )
        assertTrue("Loopback failed: $report", report.success)
        assertTrue(report.hashVerified)
        assertTrue(report.framesDropped > 0)
        assertTrue(report.avgCalibrationScore > 0.4f)
    }
}
