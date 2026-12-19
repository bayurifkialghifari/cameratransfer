package com.karuhundeveloper.cameratransfer.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.codec.OpticalLoopback
import com.karuhundeveloper.cameratransfer.codec.PayloadEnvelope
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import com.karuhundeveloper.cameratransfer.core.AppMode
import com.karuhundeveloper.cameratransfer.core.AppState
import com.karuhundeveloper.cameratransfer.core.FileGateway
import com.karuhundeveloper.cameratransfer.core.Prefs
import com.karuhundeveloper.cameratransfer.core.TransferDirection
import com.karuhundeveloper.cameratransfer.core.TransferLog
import com.karuhundeveloper.cameratransfer.core.TxSourceFile
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SubScreen { HOME, HISTORY }

@Composable
fun AirGapRoot(
    hasCameraPermission: Boolean,
    selectedFile: FileGateway.ReadFile?,
    onRequestCameraPermission: () -> Unit,
    onPickFile: () -> Unit,
    onSaveFile: (fileName: String, mimeType: String, bytes: ByteArray) -> Unit,
    onClearSelectedFile: () -> Unit,
) {
    val context = LocalContext.current
    val palette = AirGapTheme.palette
    val ui by AppState.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var screen by rememberSaveable { mutableStateOf(SubScreen.HOME) }
    var showSendSheet by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    val noBrowserMsg = stringResource(R.string.msg_no_browser)
    val clearedMsg = stringResource(R.string.msg_log_cleared)

    fun showToast(msg: String) {
        scope.launch { snackbar.showSnackbar(msg) }
    }

    fun runLoopback() {
        if (ui.loopbackRunning) return
        AppState.setLoopbackRunning(true)
        val profile = ui.profile
        scope.launch {
            val report = withContext(Dispatchers.Default) {
                OpticalLoopback.run(OpticalLoopback.LoopbackConfig(profile = profile))
            }
            TransferLog.record(
                direction = TransferDirection.LOOPBACK,
                fileName = report.fileName,
                payloadBytes = report.payloadBytes,
                sourceBlocks = report.sourceBlocks,
                profile = report.profile,
                framesSeen = report.framesGenerated,
                framesDropped = report.framesDropped + report.framesRejected,
                rsErrorsCorrected = report.rsErrorsCorrected,
                overheadPercent = report.overheadPercent,
                avgCalibration = report.avgCalibrationScore,
                elapsedMs = report.elapsedMs,
                sha256Short = report.sha256Short,
                verified = report.hashVerified,
            )
            AppState.refreshHistory()
            AppState.setLoopbackRunning(false)
            if (report.success) {
                showToast(
                    context.getString(
                        R.string.msg_loopback_ok,
                        report.sha256Short,
                        report.framesDropped + report.framesRejected,
                        report.overheadPercent,
                    ),
                )
            } else {
                showToast(context.getString(R.string.msg_loopback_fail, report.errorMessage ?: "error"))
            }
        }
    }

    when (ui.mode) {
        AppMode.TRANSMITTING -> {
            val src = AppState.pendingTxFile
            if (src != null) {
                TransmitScreen(
                    source = src,
                    onClose = {
                        AppState.pendingTxFile = null
                        AppState.setMode(AppMode.IDLE)
                    },
                )
            } else {
                AppState.setMode(AppMode.IDLE)
            }
        }

        AppMode.RECEIVING -> {
            ReceiveScreen(
                profile = ui.profile,
                rx = ui.rx,
                hasCameraPermission = hasCameraPermission,
                onSelectProfile = { p ->
                    AppState.setProfile(p)
                    Prefs.saveProfile(context, p)
                },
                onRequestPermission = onRequestCameraPermission,
                onClose = {
                    AppState.resetRx()
                    AppState.setMode(AppMode.IDLE)
                },
            )

            val envBytes = ui.rx.completedEnvelope
            val meta = ui.rx.completedMeta
            if (envBytes != null && meta != null) {
                ReconstructedSheet(
                    rx = ui.rx,
                    envelopeBytes = envBytes,
                    meta = meta,
                    onSave = { unpacked ->
                        onSaveFile(unpacked.fileName, unpacked.mimeType, unpacked.payload)
                        AppState.resetRx()
                        AppState.setMode(AppMode.IDLE)
                    },
                    onDiscard = {
                        AppState.resetRx()
                        AppState.setMode(AppMode.IDLE)
                    },
                )
            }
        }

        AppMode.IDLE -> {
            Scaffold(
                containerColor = palette.background,
                snackbarHost = { SnackbarHost(hostState = snackbar) },
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (screen) {
                        SubScreen.HOME -> HomeScreen(
                            profile = ui.profile,
                            history = ui.history,
                            onSelectProfile = { p ->
                                AppState.setProfile(p)
                                Prefs.saveProfile(context, p)
                            },
                            onOpenSend = { showSendSheet = true },
                            onOpenReceive = {
                                AppState.resetRx()
                                AppState.setMode(AppMode.RECEIVING)
                            },
                            onOpenHistory = { screen = SubScreen.HISTORY },
                            onOpenMenu = { showMenu = true },
                            onOpenHelp = { showHelp = true },
                            onOpenGitHub = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://github.com/bayurifkialghifari/cameratransfer"),
                                        ),
                                    )
                                }.onFailure { showToast(noBrowserMsg) }
                            },
                        )

                        SubScreen.HISTORY -> HistoryScreen(
                            entries = ui.history,
                            onBack = { screen = SubScreen.HOME },
                            onRequestClear = { showClearDialog = true },
                        )
                    }
                }
            }
        }
    }

    if (showSendSheet) {
        SendSetupSheet(
            selectedFile = selectedFile,
            initialProfile = ui.profile,
            onPickFile = onPickFile,
            onDismiss = {
                showSendSheet = false
                onClearSelectedFile()
            },
            onShowMessage = { showToast(it) },
            onStartStream = { profile: TransferProfile, compress: Boolean, passphrase: String? ->
                val f = selectedFile ?: return@SendSetupSheet
                showSendSheet = false
                AppState.setProfile(profile)
                Prefs.saveProfile(context, profile)
                scope.launch {
                    val packed = withContext(Dispatchers.Default) {
                        PayloadEnvelope.pack(
                            fileName = f.fileName,
                            mimeType = f.mimeType,
                            rawBytes = f.bytes,
                            compress = compress,
                            passphrase = passphrase,
                        )
                    }
                    AppState.pendingTxFile = TxSourceFile(
                        fileName = f.fileName,
                        mimeType = f.mimeType,
                        originalBytes = f.bytes,
                        packed = packed,
                        profile = profile,
                    )
                    onClearSelectedFile()
                    AppState.setMode(AppMode.TRANSMITTING)
                }
            },
        )
    }

    if (showMenu) {
        MenuSheet(
            onRunLoopback = { runLoopback() },
            onOpenHistory = { screen = SubScreen.HISTORY },
            onOpenHelp = { showHelp = true },
            onRequestClear = { showClearDialog = true },
            onDismiss = { showMenu = false },
        )
    }

    if (showHelp) {
        HelpSheet(onDismiss = { showHelp = false })
    }

    if (showClearDialog) {
        ClearLogDialog(
            onConfirm = {
                TransferLog.clear()
                AppState.refreshHistory()
                showClearDialog = false
                showToast(clearedMsg)
            },
            onDismiss = { showClearDialog = false },
        )
    }
}
