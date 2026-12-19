package com.karuhundeveloper.cameratransfer.core

import com.karuhundeveloper.cameratransfer.codec.TransferProfile

enum class TransferDirection {
    RX,
    TX,
    LOOPBACK,
}

data class TransferEntry(
    val id: Long,
    val timestampMs: Long,
    val direction: TransferDirection,
    val fileName: String,
    val payloadBytes: Int,
    val sourceBlocks: Int,
    val profile: TransferProfile,
    val framesSeen: Int,
    val framesDropped: Int,
    val rsErrorsCorrected: Int,
    val overheadPercent: Float,
    val avgCalibration: Float?,
    val elapsedMs: Long,
    val sha256Short: String,
    val encrypted: Boolean = false,
    val compressed: Boolean = false,
    val verified: Boolean = true,
)

/**
 * Memory-only ring buffer (100 entries). File contents and passphrases are never persisted.
 */
object TransferLog {
    private const val MAX_ENTRIES = 100
    private val entries = ArrayDeque<TransferEntry>()
    private var nextId = 1L

    @Synchronized
    fun record(
        direction: TransferDirection,
        fileName: String,
        payloadBytes: Int,
        sourceBlocks: Int,
        profile: TransferProfile,
        framesSeen: Int,
        framesDropped: Int,
        rsErrorsCorrected: Int,
        overheadPercent: Float,
        avgCalibration: Float?,
        elapsedMs: Long,
        sha256Short: String,
        encrypted: Boolean = false,
        compressed: Boolean = false,
        verified: Boolean = true,
    ): TransferEntry {
        val entry = TransferEntry(
            id = nextId++,
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            fileName = fileName,
            payloadBytes = payloadBytes,
            sourceBlocks = sourceBlocks,
            profile = profile,
            framesSeen = framesSeen,
            framesDropped = framesDropped,
            rsErrorsCorrected = rsErrorsCorrected,
            overheadPercent = overheadPercent,
            avgCalibration = avgCalibration,
            elapsedMs = elapsedMs,
            sha256Short = sha256Short,
            encrypted = encrypted,
            compressed = compressed,
            verified = verified,
        )
        entries.addFirst(entry)
        while (entries.size > MAX_ENTRIES) {
            entries.removeLast()
        }
        return entry
    }

    @Synchronized
    fun snapshot(): List<TransferEntry> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
