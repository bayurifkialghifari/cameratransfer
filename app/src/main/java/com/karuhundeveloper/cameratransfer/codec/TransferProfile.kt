package com.karuhundeveloper.cameratransfer.codec

/**
 * Optical transmission profiles trading speed against color/focus resilience.
 * Exact per-frame payload bytes are derived deterministically from MatrixLayout.
 */
enum class TransferProfile(
    val id: Int,
    val gridSize: Int,
    val colorCount: Int,
    val bitsPerCell: Int,
    val rsEccPerBlock: Int,
    val rsBlockDataMax: Int,
    val targetFps: Int,
) {
    ROBUST(
        id = 0,
        gridSize = 32,
        colorCount = 4,
        bitsPerCell = 2,
        rsEccPerBlock = 20,
        rsBlockDataMax = 100,
        targetFps = 10,
    ),
    BALANCED(
        id = 1,
        gridSize = 44,
        colorCount = 4,
        bitsPerCell = 2,
        rsEccPerBlock = 24,
        rsBlockDataMax = 116,
        targetFps = 14,
    ),
    TURBO(
        id = 2,
        gridSize = 48,
        colorCount = 8,
        bitsPerCell = 3,
        rsEccPerBlock = 28,
        rsBlockDataMax = 128,
        targetFps = 15,
    );

    /** Usable packet bytes per frame (including MatrixPacket header + CRC-32C). */
    val framePacketBytes: Int by lazy {
        val rawCapacityBytes = (MatrixLayout.dataCellCount(gridSize) * bitsPerCell) / 8
        val fullCodewordMax = rsBlockDataMax + rsEccPerBlock
        val blockCount = maxOf(1, rawCapacityBytes / fullCodewordMax)
        val remainder = rawCapacityBytes - blockCount * fullCodewordMax
        val extraData = maxOf(0, remainder - rsEccPerBlock)
        val dataBytes = blockCount * rsBlockDataMax +
            if (remainder > rsEccPerBlock + 4) extraData else 0
        minOf(dataBytes, rawCapacityBytes - blockCount * rsEccPerBlock)
    }

    /** Exact Reed-Solomon block lengths (data bytes per block) that fill one frame. */
    val rsDataBlockSizes: IntArray by lazy {
        val rawCapacityBytes = (MatrixLayout.dataCellCount(gridSize) * bitsPerCell) / 8
        val fullCodewordMax = rsBlockDataMax + rsEccPerBlock
        val fullBlocks = maxOf(1, rawCapacityBytes / fullCodewordMax)
        val remainder = rawCapacityBytes - fullBlocks * fullCodewordMax
        if (remainder > rsEccPerBlock + 4) {
            IntArray(fullBlocks + 1) { idx ->
                if (idx < fullBlocks) rsBlockDataMax else remainder - rsEccPerBlock
            }
        } else {
            IntArray(fullBlocks) { rsBlockDataMax }
        }
    }

    /** Net fountain symbol payload bytes per frame (after header and CRC-32C). */
    val symbolSize: Int
        get() = framePacketBytes - MatrixPacket.OVERHEAD_BYTES

    /** Nominal net throughput at 0% loss (bytes/sec). */
    val nominalBytesPerSec: Int
        get() = symbolSize * targetFps

    companion object {
        fun fromId(id: Int): TransferProfile = entries.firstOrNull { it.id == id } ?: BALANCED
    }
}
