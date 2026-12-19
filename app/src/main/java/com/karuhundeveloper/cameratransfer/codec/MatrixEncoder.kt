package com.karuhundeveloper.cameratransfer.codec

/**
 * Pure-Kotlin rendered optical matrix frame ready for Compose Canvas or synthetic loopback tests.
 */
data class MatrixFrame(
    val gridSize: Int,
    val colorCount: Int,
    val esi: Int,
    val systematic: Boolean,
    val cellsArgb: IntArray, // gridSize * gridSize ARGB pixels (excludes external quiet zone)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MatrixFrame) return false
        return gridSize == other.gridSize && colorCount == other.colorCount &&
            esi == other.esi && cellsArgb.contentEquals(other.cellsArgb)
    }

    override fun hashCode(): Int {
        var r = gridSize
        r = 31 * r + colorCount
        r = 31 * r + esi
        r = 31 * r + cellsArgb.contentHashCode()
        return r
    }
}

/**
 * Encodes a [MatrixPacket] into a color-calibrated [MatrixFrame]:
 *   1. Serializes packet + CRC-32C
 *   2. Splits into profile-sized Reed-Solomon blocks and appends parity
 *   3. Byte-interleaves across RS blocks (burst-glare resilience)
 *   4. Packs bit stream into [bitsPerCell] color palette indices
 *   5. Scatters across interleaved data cells around finders & calibration patches
 */
object MatrixEncoder {

    fun encode(packet: MatrixPacket, profile: TransferProfile): MatrixFrame {
        val raw = packet.encode()
        val expected = profile.framePacketBytes
        val padded = if (raw.size == expected) {
            raw
        } else {
            ByteArray(expected).also { System.arraycopy(raw, 0, it, 0, minOf(raw.size, expected)) }
        }

        val blockSizes = profile.rsDataBlockSizes
        val ecc = profile.rsEccPerBlock
        val encodedBlocks = Array(blockSizes.size) { i -> ByteArray(0) }
        var offset = 0
        var maxCodewordLen = 0
        for (i in blockSizes.indices) {
            val len = blockSizes[i]
            val chunk = padded.copyOfRange(offset, offset + len)
            offset += len
            val cw = ReedSolomon.encode(chunk, ecc)
            encodedBlocks[i] = cw
            if (cw.size > maxCodewordLen) maxCodewordLen = cw.size
        }

        // Round-robin byte interleaving across RS codewords.
        val totalCodewordBytes = encodedBlocks.sumOf { it.size }
        val interleaved = ByteArray(totalCodewordBytes)
        var outIdx = 0
        for (pos in 0 until maxCodewordLen) {
            for (blk in encodedBlocks.indices) {
                val cw = encodedBlocks[blk]
                if (pos < cw.size) {
                    interleaved[outIdx++] = cw[pos]
                }
            }
        }

        val g = profile.gridSize
        val colorCount = profile.colorCount
        val bitsPerCell = profile.bitsPerCell
        val palette = ColorPalette.forCount(colorCount)
        val spec = MatrixLayout.specFor(g, colorCount)

        val cells = IntArray(g * g)
        MatrixLayout.paintStaticChrome(cells, g, colorCount)

        // Pack bytes MSB-first into bitsPerCell palette symbols.
        var bitBuf = 0
        var bitsInBuf = 0
        var byteIdx = 0
        val mask = (1 shl bitsPerCell) - 1
        val indices = spec.dataCellIndices
        for (ci in indices.indices) {
            while (bitsInBuf < bitsPerCell) {
                val nextByte = if (byteIdx < interleaved.size) interleaved[byteIdx++].toInt() and 0xFF else 0
                bitBuf = (bitBuf shl 8) or nextByte
                bitsInBuf += 8
            }
            val shift = bitsInBuf - bitsPerCell
            val sym = (bitBuf ushr shift) and mask
            bitsInBuf -= bitsPerCell
            cells[indices[ci]] = palette[sym]
        }

        return MatrixFrame(
            gridSize = g,
            colorCount = colorCount,
            esi = packet.esi,
            systematic = packet.systematic,
            cellsArgb = cells,
        )
    }
}
