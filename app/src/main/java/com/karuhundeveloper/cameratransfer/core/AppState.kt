package com.karuhundeveloper.cameratransfer.core

import com.karuhundeveloper.cameratransfer.codec.FountainProgress
import com.karuhundeveloper.cameratransfer.codec.PayloadEnvelope
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppMode {
    IDLE,
    TRANSMITTING,
    RECEIVING,
}

data class TxSourceFile(
    val fileName: String,
    val mimeType: String,
    val originalBytes: ByteArray,
    val packed: PayloadEnvelope.Packed,
    val profile: TransferProfile,
)

data class TxUiSnapshot(
    val fileName: String = "",
    val profile: TransferProfile = TransferProfile.BALANCED,
    val originalSize: Int = 0,
    val wireSize: Int = 0,
    val compressed: Boolean = false,
    val encrypted: Boolean = false,
    val sourceBlocks: Int = 0,
    val frameIndex: Int = 0,
    val isSystematic: Boolean = true,
    val paused: Boolean = false,
    val actualFps: Float = 0f,
    val elapsedSec: Float = 0f,
)

data class RxUiSnapshot(
    val active: Boolean = false,
    val locked: Boolean = false,
    val decodeFps: Float = 0f,
    val totalFramesSeen: Int = 0,
    val acceptedFrames: Int = 0,
    val rsErrorsCorrected: Int = 0,
    val noQuadDrops: Int = 0,
    val calibrationDrops: Int = 0,
    val rsDrops: Int = 0,
    val crcDrops: Int = 0,
    val calibrationConfidence: Float = 0f,
    /** Normalized [0..1] quad outer corners in preview view space (x0,y0, x1,y1, x2,y2, x3,y3). */
    val quadNormalized: FloatArray? = null,
    val progress: FountainProgress? = null,
    val elapsedSec: Float = 0f,
    val completedEnvelope: ByteArray? = null,
    val completedMeta: PayloadEnvelope.Metadata? = null,
    val errorMessage: String? = null,
)

data class AirGapUiState(
    val mode: AppMode = AppMode.IDLE,
    val profile: TransferProfile = TransferProfile.BALANCED,
    val tx: TxUiSnapshot = TxUiSnapshot(),
    val rx: RxUiSnapshot = RxUiSnapshot(),
    val loopbackRunning: Boolean = false,
    val history: List<TransferEntry> = emptyList(),
)

object AppState {
    private val _state = MutableStateFlow(AirGapUiState())
    val state: StateFlow<AirGapUiState> = _state.asStateFlow()

    var pendingTxFile: TxSourceFile? = null

    fun setProfile(profile: TransferProfile) {
        _state.update { it.copy(profile = profile) }
    }

    fun setMode(mode: AppMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun updateTx(transform: (TxUiSnapshot) -> TxUiSnapshot) {
        _state.update { it.copy(tx = transform(it.tx)) }
    }

    fun updateRx(rx: RxUiSnapshot) {
        _state.update { it.copy(rx = rx) }
    }

    fun resetRx() {
        _state.update { it.copy(rx = RxUiSnapshot()) }
    }

    fun setLoopbackRunning(running: Boolean) {
        _state.update { it.copy(loopbackRunning = running) }
    }

    fun refreshHistory() {
        _state.update { it.copy(history = TransferLog.snapshot()) }
    }
}
