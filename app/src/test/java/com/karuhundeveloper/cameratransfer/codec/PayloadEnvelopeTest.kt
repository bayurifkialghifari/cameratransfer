package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class PayloadEnvelopeTest {

    @Test
    fun roundTripWithCompression() {
        val text = "AirGapStream zero-ACK fountain coding! ".repeat(80).toByteArray()
        val packed = PayloadEnvelope.pack("notes.txt", "text/plain", text, compress = true)
        assertTrue(packed.compressed)
        assertTrue(packed.wireSize < text.size)

        val unpacked = PayloadEnvelope.unpack(packed.envelopeBytes)
        assertTrue(unpacked is PayloadEnvelope.UnpackResult.Success)
        val ok = (unpacked as PayloadEnvelope.UnpackResult.Success).data
        assertEquals("notes.txt", ok.fileName)
        assertEquals("text/plain", ok.mimeType)
        assertTrue(ok.hashVerified)
        assertArrayEquals(text, ok.payload)
    }

    @Test
    fun roundTripSkipsCompressionOnRandomBinary() {
        val rng = Random(1234)
        val raw = ByteArray(1024).also { rng.nextBytes(it) }
        val packed = PayloadEnvelope.pack("blob.bin", "application/octet-stream", raw, compress = true)
        assertFalse(packed.compressed)

        val res = PayloadEnvelope.unpack(packed.envelopeBytes)
        assertTrue(res is PayloadEnvelope.UnpackResult.Success)
        assertArrayEquals(raw, (res as PayloadEnvelope.UnpackResult.Success).data.payload)
    }

    @Test
    fun encryptedArchiveRoundTripAndWrongPasswordRejected() {
        val raw = "super-secret-keys-for-airgap".toByteArray()
        val packed = PayloadEnvelope.pack(
            fileName = "secrets.tar",
            mimeType = "application/x-tar",
            rawBytes = raw,
            compress = true,
            passphrase = "correct horse battery staple",
        )
        assertTrue(packed.encrypted)

        val meta = PayloadEnvelope.inspect(packed.envelopeBytes)
        assertNotNull(meta)
        assertTrue(meta!!.encrypted)
        assertEquals("secrets.tar", meta.fileName)

        assertTrue(PayloadEnvelope.unpack(packed.envelopeBytes) is PayloadEnvelope.UnpackResult.PassphraseRequired)
        assertTrue(PayloadEnvelope.unpack(packed.envelopeBytes, "wrong") is PayloadEnvelope.UnpackResult.Error)

        val ok = PayloadEnvelope.unpack(packed.envelopeBytes, "correct horse battery staple")
        assertTrue(ok is PayloadEnvelope.UnpackResult.Success)
        assertArrayEquals(raw, (ok as PayloadEnvelope.UnpackResult.Success).data.payload)
    }
}
