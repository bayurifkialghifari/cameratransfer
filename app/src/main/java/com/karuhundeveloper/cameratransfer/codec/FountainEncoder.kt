package com.karuhundeveloper.cameratransfer.codec

import kotlin.math.ceil

/**
 * Rateless Systematic LT Fountain Encoder.
 *
 * Pass 1 (systematic): emits every source block ESI in 0..K-1 in deterministic shuffled order
 * so a low-loss capture finishes instantly with minimal CPU.
 * Pass 2 (rateless fountain): emits infinite Robust Soliton XOR combinations ESI = K, K+1, ...
 * Zero return channel (zero ACK) is required.
 */
class FountainEncoder(
    val envelopeBytes: ByteArray,
    val profile: TransferProfile,
    sessionIdOverride: Int? = null,
) {
    val symbolSize: Int = profile.symbolSize
    val totalEnvelopeBytes: Int = envelopeBytes.size
    val sourceBlocks: Int = maxOf(1, ceil(totalEnvelopeBytes.toDouble() / symbolSize).toInt())
    val sessionId: Int = sessionIdOverride ?: computeSessionId(envelopeBytes, profile.id)

    private val blocks: Array<ByteArray>
    private val systematicOrder: IntArray
    private val cdf: DoubleArray = RobustSoliton.buildCdf(sourceBlocks)
    private var cursor: Int = 0

    init {
        require(totalEnvelopeBytes > 0) { "Envelope cannot be empty" }
        require(sourceBlocks <= MAX_SOURCE_BLOCKS) {
            "File too large for single optical stream ($sourceBlocks blocks > $MAX_SOURCE_BLOCKS max)"
        }
        blocks = Array(sourceBlocks) { idx ->
            val start = idx * symbolSize
            val end = minOf(start + symbolSize, totalEnvelopeBytes)
            val block = ByteArray(symbolSize)
            if (start < end) {
                System.arraycopy(envelopeBytes, start, block, 0, end - start)
            }
            block
        }

        // Fisher-Yates shuffle of systematic indices so even partial capture spreads evenly.
        systematicOrder = IntArray(sourceBlocks) { it }
        val rng = RobustSoliton.Prng(sessionId.toLong() xor -0x5A5A0F0FEDCB9988L)
        for (i in sourceBlocks - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = systematicOrder[i]
            systematicOrder[i] = systematicOrder[j]
            systematicOrder[j] = tmp
        }
    }

    /** Generates the next optical MatrixPacket indefinitely. */
    fun nextPacket(): MatrixPacket {
        val current = cursor++
        val isSystematic = current < sourceBlocks
        val esi = if (isSystematic) systematicOrder[current] else current
        return packetForEsi(esi)
    }

    /** Generates packet for an explicit [esi] (deterministic & pure). */
    fun packetForEsi(esi: Int): MatrixPacket {
        val isSystematic = esi in 0 until sourceBlocks
        val payload = if (isSystematic) {
            blocks[esi].copyOf()
        } else {
            val neighbors = RobustSoliton.neighborsForEsi(sessionId, esi, sourceBlocks, cdf)
            val out = ByteArray(symbolSize)
            for (idx in neighbors) {
                val src = blocks[idx]
                for (b in 0 until symbolSize) {
                    out[b] = (out[b].toInt() xor src[b].toInt()).toByte()
                }
            }
            out
        }
        return MatrixPacket(
            profileId = profile.id,
            sessionId = sessionId,
            sourceBlocks = sourceBlocks,
            totalEnvelopeBytes = totalEnvelopeBytes,
            systematic = isSystematic,
            esi = esi,
            symbolData = payload,
        )
    }

    /** Resets emission cursor back to the systematic pass. */
    fun reset() {
        cursor = 0
    }

    companion object {
        const val MAX_SOURCE_BLOCKS = 2048

        private fun computeSessionId(bytes: ByteArray, profileId: Int): Int {
            val crc = Crc32C.compute(bytes)
            val mix = crc xor (bytes.size * 0x9E3779B9.toInt()) xor (profileId shl 12)
            return ((mix ushr 16) xor mix) and 0xFFFF
        }
    }
}
