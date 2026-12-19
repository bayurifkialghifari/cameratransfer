package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ReedSolomonTest {

    @Test
    fun roundTripNoErrors() {
        val data = ByteArray(100) { (it * 31 + 7).toByte() }
        val encoded = ReedSolomon.encode(data, eccSymbols = 20)
        val decoded = ReedSolomon.decode(encoded, eccSymbols = 20)
        assertNotNull(decoded)
        assertArrayEquals(data, decoded!!.data)
        assertEquals(0, decoded.errorsCorrected)
    }

    @Test
    fun correctsMaxSymbolsAndParityErrors() {
        val rng = Random(42)
        val data = ByteArray(116).also { rng.nextBytes(it) }
        val ecc = 24 // corrects up to 12 errors
        val encoded = ReedSolomon.encode(data, ecc)

        val positions = (encoded.indices).shuffled(rng).take(12)
        for (p in positions) {
            encoded[p] = (encoded[p].toInt() xor (1 + rng.nextInt(254))).toByte()
        }

        val decoded = ReedSolomon.decode(encoded, ecc)
        assertNotNull(decoded)
        assertArrayEquals(data, decoded!!.data)
        assertEquals(12, decoded.errorsCorrected)
    }

    @Test
    fun rejectsUncorrectableErrors() {
        val data = ByteArray(64) { it.toByte() }
        val ecc = 16 // corrects up to 8 errors
        val encoded = ReedSolomon.encode(data, ecc)
        for (i in 0 until 10) {
            encoded[i * 3] = (encoded[i * 3].toInt() xor 0xFF).toByte()
        }
        assertNull(ReedSolomon.decode(encoded, ecc))
    }

    @Test
    fun crc32cDetectsSingleBitFlip() {
        val payload = "AirGapStream-CRC32C".toByteArray()
        val wire = payload + ByteArray(4)
        val crc = Crc32C.compute(payload)
        Crc32C.writeIntBE(wire, payload.size, crc)
        assertTrue(Crc32C.verify(wire))
        wire[5] = (wire[5].toInt() xor 0x01).toByte()
        assertTrue(!Crc32C.verify(wire))
    }
}
