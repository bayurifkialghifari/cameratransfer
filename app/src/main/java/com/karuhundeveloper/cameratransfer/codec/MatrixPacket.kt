package com.karuhundeveloper.cameratransfer.codec

import java.nio.ByteBuffer

/**
 * Self-contained optical frame packet protected by CRC-32C.
 *
 * Wire format:
 *   [0]      version (4b = 1) | profileId (4b)
 *   [1..2]   sessionId (uint16 BE)
 *   [3..4]   sourceBlockCount K (uint16 BE)
 *   [5..8]   totalEnvelopeBytes (uint32 BE)
 *   [9]      flags (bit0 = systematic block)
 *   [10..13] esi — Encoding Symbol ID / PRNG seed (uint32 BE)
 *   [14..15] symbolSize (uint16 BE)
 *   [16..]   symbolData (symbolSize bytes)
 *   [last 4] CRC-32C over [0 .. end-4)
 */
data class MatrixPacket(
    val profileId: Int,
    val sessionId: Int,
    val sourceBlocks: Int,
    val totalEnvelopeBytes: Int,
    val systematic: Boolean,
    val esi: Int,
    val symbolData: ByteArray,
) {
    fun encode(): ByteArray {
        val total = HEADER_BYTES + symbolData.size + CRC_BYTES
        val buf = ByteBuffer.allocate(total)
        buf.put(((VERSION shl 4) or (profileId and 0x0F)).toByte())
        buf.putShort((sessionId and 0xFFFF).toShort())
        buf.putShort((sourceBlocks and 0xFFFF).toShort())
        buf.putInt(totalEnvelopeBytes)
        buf.put((if (systematic) FLAG_SYSTEMATIC else 0).toByte())
        buf.putInt(esi)
        buf.putShort((symbolData.size and 0xFFFF).toShort())
        buf.put(symbolData)
        val out = buf.array()
        val crc = Crc32C.compute(out, 0, total - CRC_BYTES)
        Crc32C.writeIntBE(out, total - CRC_BYTES, crc)
        return out
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MatrixPacket) return false
        return profileId == other.profileId &&
            sessionId == other.sessionId &&
            sourceBlocks == other.sourceBlocks &&
            totalEnvelopeBytes == other.totalEnvelopeBytes &&
            systematic == other.systematic &&
            esi == other.esi &&
            symbolData.contentEquals(other.symbolData)
    }

    override fun hashCode(): Int {
        var result = profileId
        result = 31 * result + sessionId
        result = 31 * result + sourceBlocks
        result = 31 * result + totalEnvelopeBytes
        result = 31 * result + systematic.hashCode()
        result = 31 * result + esi
        result = 31 * result + symbolData.contentHashCode()
        return result
    }

    companion object {
        const val VERSION = 1
        const val HEADER_BYTES = 16
        const val CRC_BYTES = 4
        const val OVERHEAD_BYTES = HEADER_BYTES + CRC_BYTES
        const val FLAG_SYSTEMATIC = 0x01

        fun decode(raw: ByteArray): MatrixPacket? {
            if (raw.size < OVERHEAD_BYTES + 1) return null
            if (!Crc32C.verify(raw)) return null
            val buf = ByteBuffer.wrap(raw, 0, raw.size - CRC_BYTES)
            val vp = buf.get().toInt() and 0xFF
            val version = vp ushr 4
            val profileId = vp and 0x0F
            if (version != VERSION) return null
            val sessionId = buf.getShort().toInt() and 0xFFFF
            val sourceBlocks = buf.getShort().toInt() and 0xFFFF
            val totalEnvelopeBytes = buf.getInt()
            val flags = buf.get().toInt() and 0xFF
            val esi = buf.getInt()
            val symbolSize = buf.getShort().toInt() and 0xFFFF
            if (sourceBlocks <= 0 || totalEnvelopeBytes <= 0 || symbolSize <= 0) return null
            if (symbolSize > buf.remaining()) return null
            val data = ByteArray(symbolSize).also { buf.get(it) }
            return MatrixPacket(
                profileId = profileId,
                sessionId = sessionId,
                sourceBlocks = sourceBlocks,
                totalEnvelopeBytes = totalEnvelopeBytes,
                systematic = (flags and FLAG_SYSTEMATIC) != 0,
                esi = esi,
                symbolData = data,
            )
        }
    }
}
