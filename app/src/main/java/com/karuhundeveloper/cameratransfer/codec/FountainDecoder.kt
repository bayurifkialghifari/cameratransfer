package com.karuhundeveloper.cameratransfer.codec

/**
 * Block status exposed to the receiver UI for the real live Block Coverage Map.
 */
object BlockState {
    const val MISSING: Byte = 0
    const val EQUATION: Byte = 1
    const val SOLVED: Byte = 2
}

data class FountainProgress(
    val sessionId: Int,
    val sourceBlocks: Int,
    val symbolSize: Int,
    val totalEnvelopeBytes: Int,
    val uniquePackets: Int,
    val duplicatePackets: Int,
    val rank: Int,
    val solvedDirectly: Int,
    val isComplete: Boolean,
    val blockStates: ByteArray,
) {
    val fraction: Float
        get() = if (sourceBlocks <= 0) 0f else rank.toFloat() / sourceBlocks.toFloat()

    val overheadRatio: Float
        get() = if (sourceBlocks <= 0 || uniquePackets <= sourceBlocks) {
            0f
        } else {
            (uniquePackets - sourceBlocks).toFloat() / sourceBlocks.toFloat()
        }
}

/**
 * Zero-ACK Fountain Decoder using on-the-fly GF(2) Gaussian Elimination (OFGE).
 *
 * Every incoming packet is converted to a sparse bit-row over GF(2) indexed by its
 * deterministic Robust Soliton neighbor set, then reduced incrementally into row-echelon
 * form. As soon as rank reaches K, exact back-substitution recovers all K original blocks
 * with near-0% coding overhead — even for small K and heavy (30–75%) frame loss.
 */
class FountainDecoder {

    private class BitRow(
        val mask: LongArray,
        val data: ByteArray,
    ) {
        fun lowestSetBit(): Int {
            for (w in mask.indices) {
                val word = mask[w]
                if (word != 0L) {
                    return (w shl 6) + java.lang.Long.numberOfTrailingZeros(word)
                }
            }
            return -1
        }

        fun isSingleton(pivot: Int): Boolean {
            val pivotWord = pivot ushr 6
            val pivotBit = 1L shl (pivot and 63)
            for (w in mask.indices) {
                val expected = if (w == pivotWord) pivotBit else 0L
                if (mask[w] != expected) return false
            }
            return true
        }

        fun xorWith(other: BitRow) {
            for (w in mask.indices) {
                mask[w] = mask[w] xor other.mask[w]
            }
            val d = data
            val o = other.data
            for (i in d.indices) {
                d[i] = (d[i].toInt() xor o[i].toInt()).toByte()
            }
        }
    }

    var sessionId: Int = -1
        private set
    var sourceBlocks: Int = 0
        private set
    var symbolSize: Int = 0
        private set
    var totalEnvelopeBytes: Int = 0
        private set

    private var cdf: DoubleArray = DoubleArray(0)
    private var wordCount: Int = 0
    private var pivots: Array<BitRow?> = emptyArray()
    private var blockStates: ByteArray = ByteArray(0)
    private var seenEsi: HashSet<Int> = HashSet()

    var uniquePackets: Int = 0
        private set
    var duplicatePackets: Int = 0
        private set
    var rank: Int = 0
        private set
    var solvedDirectly: Int = 0
        private set
    var isComplete: Boolean = false
        private set

    private var reconstructed: ByteArray? = null

    enum class AcceptStatus {
        NEW_RANK,
        REDUNDANT,
        DUPLICATE,
        WRONG_SESSION,
        ALREADY_COMPLETE,
    }

    fun reset() {
        sessionId = -1
        sourceBlocks = 0
        symbolSize = 0
        totalEnvelopeBytes = 0
        cdf = DoubleArray(0)
        wordCount = 0
        pivots = emptyArray()
        blockStates = ByteArray(0)
        seenEsi.clear()
        uniquePackets = 0
        duplicatePackets = 0
        rank = 0
        solvedDirectly = 0
        isComplete = false
        reconstructed = null
    }

    fun ingest(packet: MatrixPacket): AcceptStatus {
        if (sourceBlocks == 0) {
            initSession(packet)
        } else if (packet.sessionId != sessionId || packet.sourceBlocks != sourceBlocks ||
            packet.symbolData.size != symbolSize || packet.totalEnvelopeBytes != totalEnvelopeBytes
        ) {
            return AcceptStatus.WRONG_SESSION
        }

        if (isComplete) return AcceptStatus.ALREADY_COMPLETE

        if (!seenEsi.add(packet.esi)) {
            duplicatePackets++
            return AcceptStatus.DUPLICATE
        }
        uniquePackets++

        val neighbors = RobustSoliton.neighborsForEsi(sessionId, packet.esi, sourceBlocks, cdf)
        val mask = LongArray(wordCount)
        for (idx in neighbors) {
            mask[idx ushr 6] = mask[idx ushr 6] or (1L shl (idx and 63))
        }
        val row = BitRow(mask, packet.symbolData.copyOf())

        // Incremental row-echelon elimination.
        while (true) {
            val pivot = row.lowestSetBit()
            if (pivot < 0) {
                return AcceptStatus.REDUNDANT
            }
            val existing = pivots[pivot]
            if (existing != null) {
                row.xorWith(existing)
            } else {
                pivots[pivot] = row
                rank++
                if (row.isSingleton(pivot)) {
                    blockStates[pivot] = BlockState.SOLVED
                    solvedDirectly++
                } else {
                    blockStates[pivot] = BlockState.EQUATION
                }
                if (rank == sourceBlocks) {
                    finalizeReconstruction()
                }
                return AcceptStatus.NEW_RANK
            }
        }
    }

    fun reconstructedBytes(): ByteArray? = reconstructed

    fun progress(): FountainProgress = FountainProgress(
        sessionId = sessionId,
        sourceBlocks = sourceBlocks,
        symbolSize = symbolSize,
        totalEnvelopeBytes = totalEnvelopeBytes,
        uniquePackets = uniquePackets,
        duplicatePackets = duplicatePackets,
        rank = rank,
        solvedDirectly = solvedDirectly,
        isComplete = isComplete,
        blockStates = blockStates.copyOf(),
    )

    private fun initSession(packet: MatrixPacket) {
        sessionId = packet.sessionId
        sourceBlocks = packet.sourceBlocks
        symbolSize = packet.symbolData.size
        totalEnvelopeBytes = packet.totalEnvelopeBytes
        cdf = RobustSoliton.buildCdf(sourceBlocks)
        wordCount = (sourceBlocks + 63) ushr 6
        pivots = arrayOfNulls(sourceBlocks)
        blockStates = ByteArray(sourceBlocks)
    }

    /** Back-substitutes upper-triangular GF(2) basis rows into exact source blocks. */
    private fun finalizeReconstruction() {
        val solved = Array(sourceBlocks) { ByteArray(symbolSize) }
        for (p in sourceBlocks - 1 downTo 0) {
            val row = pivots[p] ?: return
            val data = row.data.copyOf()
            // Clear every column q > p set in row.mask using already-solved[q].
            val startWord = p ushr 6
            for (w in startWord until wordCount) {
                var word = row.mask[w]
                if (w == startWord) {
                    // Mask out bit p itself and anything below p.
                    val bitIdx = p and 63
                    word = if (bitIdx == 63) 0L else word ushr (bitIdx + 1)
                    var q = (w shl 6) + bitIdx + 1
                    while (word != 0L) {
                        val tz = java.lang.Long.numberOfTrailingZeros(word)
                        val col = q + tz
                        val s = solved[col]
                        for (b in 0 until symbolSize) {
                            data[b] = (data[b].toInt() xor s[b].toInt()).toByte()
                        }
                        word = word and (word - 1)
                    }
                } else {
                    val base = w shl 6
                    while (word != 0L) {
                        val tz = java.lang.Long.numberOfTrailingZeros(word)
                        val col = base + tz
                        val s = solved[col]
                        for (b in 0 until symbolSize) {
                            data[b] = (data[b].toInt() xor s[b].toInt()).toByte()
                        }
                        word = word and (word - 1)
                    }
                }
            }
            solved[p] = data
            blockStates[p] = BlockState.SOLVED
        }

        val out = ByteArray(totalEnvelopeBytes)
        var written = 0
        for (i in 0 until sourceBlocks) {
            val toCopy = minOf(symbolSize, totalEnvelopeBytes - written)
            if (toCopy <= 0) break
            System.arraycopy(solved[i], 0, out, written, toCopy)
            written += toCopy
        }
        reconstructed = out
        solvedDirectly = sourceBlocks
        isComplete = true
    }
}
