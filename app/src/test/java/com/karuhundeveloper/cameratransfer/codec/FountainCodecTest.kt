package com.karuhundeveloper.cameratransfer.codec

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FountainCodecTest {

    @Test
    fun systematicZeroLossCompletesInExactKPackets() {
        val data = ByteArray(10_000) { (it * 19 + 5).toByte() }
        val encoder = FountainEncoder(data, TransferProfile.BALANCED)
        val decoder = FountainDecoder()

        repeat(encoder.sourceBlocks) {
            decoder.ingest(encoder.nextPacket())
        }
        assertTrue(decoder.isComplete)
        assertEquals(encoder.sourceBlocks, decoder.uniquePackets)
        assertArrayEquals(data, decoder.reconstructedBytes())
    }

    @Test
    fun recoversUnder40To75PercentRandomDropsAndDuplicates() {
        val sizes = listOf(128, 2_500, 12_000, 48_000)
        val dropRates = listOf(0.40f, 0.60f, 0.75f)
        val rng = Random(98765)

        for (size in sizes) {
            val data = ByteArray(size).also { rng.nextBytes(it) }
            for (dropRate in dropRates) {
                val encoder = FountainEncoder(data, TransferProfile.BALANCED)
                val decoder = FountainDecoder()
                val collected = ArrayList<MatrixPacket>()

                // Stream packets with heavy drops + occasional duplicates until complete.
                var sent = 0
                val maxSent = maxOf(100, (encoder.sourceBlocks / (1f - dropRate) * 3f).toInt())
                while (!decoder.isComplete && sent < maxSent) {
                    val p = encoder.nextPacket()
                    sent++
                    if (rng.nextFloat() < dropRate) continue
                    collected.add(p)
                    decoder.ingest(p)
                    // Inject a duplicate packet 15% of the time.
                    if (rng.nextFloat() < 0.15f && collected.isNotEmpty()) {
                        decoder.ingest(collected[rng.nextInt(collected.size)])
                    }
                }

                assertTrue(
                    "Failed for size=$size drop=$dropRate (rank=${decoder.rank}/${encoder.sourceBlocks} sent=$sent)",
                    decoder.isComplete,
                )
                assertArrayEquals(data, decoder.reconstructedBytes())
                // GF(2) GE keeps coding overhead tight even under 40–75% random drops.
                // Tiny K (<=16) naturally sees small-integer variance (+2..6 packets).
                val maxOverhead = if (encoder.sourceBlocks <= 16) 0.65f else 0.25f
                assertTrue(
                    "Unexpectedly high overhead ${decoder.progress().overheadRatio} for K=${encoder.sourceBlocks} drop=$dropRate",
                    decoder.progress().overheadRatio <= maxOverhead,
                )
            }
        }
    }

    @Test
    fun rejectsStaleSessionPackets() {
        val encA = FountainEncoder(ByteArray(3_000) { 1 }, TransferProfile.ROBUST, sessionIdOverride = 0x1111)
        val encB = FountainEncoder(ByteArray(3_000) { 2 }, TransferProfile.ROBUST, sessionIdOverride = 0x2222)
        val decoder = FountainDecoder()

        decoder.ingest(encA.nextPacket())
        val status = decoder.ingest(encB.nextPacket())
        assertEquals(FountainDecoder.AcceptStatus.WRONG_SESSION, status)
        assertNotNull(decoder.progress())
    }
}
