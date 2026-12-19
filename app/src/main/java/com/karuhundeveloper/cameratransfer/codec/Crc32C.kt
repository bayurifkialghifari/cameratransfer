package com.karuhundeveloper.cameratransfer.codec

/**
 * CRC-32C (Castagnoli, reflected polynomial 0x82F63B78).
 * Extremely low false-accept probability on corrupted optical frames.
 */
object Crc32C {
    private const val POLY = 0x82F63B78.toInt()
    private val table = IntArray(256).also { t ->
        for (i in 0 until 256) {
            var c = i
            repeat(8) {
                c = if ((c and 1) != 0) (c ushr 1) xor POLY else c ushr 1
            }
            t[i] = c
        }
    }

    fun compute(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        var crc = -1 // 0xFFFFFFFF
        val end = offset + length
        for (i in offset until end) {
            val idx = (crc xor (data[i].toInt() and 0xFF)) and 0xFF
            crc = (crc ushr 8) xor table[idx]
        }
        return crc xor -1
    }

    fun verify(frameWithCrc: ByteArray): Boolean {
        if (frameWithCrc.size < 4) return false
        val bodyLen = frameWithCrc.size - 4
        val expected = compute(frameWithCrc, 0, bodyLen)
        val actual = readIntBE(frameWithCrc, bodyLen)
        return expected == actual
    }

    fun writeIntBE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }

    fun readIntBE(src: ByteArray, offset: Int): Int {
        return ((src[offset].toInt() and 0xFF) shl 24) or
            ((src[offset + 1].toInt() and 0xFF) shl 16) or
            ((src[offset + 2].toInt() and 0xFF) shl 8) or
            (src[offset + 3].toInt() and 0xFF)
    }
}
