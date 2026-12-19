package com.karuhundeveloper.cameratransfer.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.codec.ColorPalette
import com.karuhundeveloper.cameratransfer.codec.FountainEncoder
import com.karuhundeveloper.cameratransfer.codec.MatrixEncoder
import com.karuhundeveloper.cameratransfer.codec.MatrixFrame
import com.karuhundeveloper.cameratransfer.codec.MatrixLayout
import com.karuhundeveloper.cameratransfer.core.AppState
import com.karuhundeveloper.cameratransfer.core.TransferDirection
import com.karuhundeveloper.cameratransfer.core.TransferLog
import com.karuhundeveloper.cameratransfer.core.TxSourceFile
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import com.karuhundeveloper.cameratransfer.util.formatBytes
import com.karuhundeveloper.cameratransfer.util.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Full-screen high-speed optical transmitter.
 * Forces maximum screen brightness & FLAG_KEEP_SCREEN_ON for glare-free scanning,
 * restoring original window state cleanly when closed.
 */
@Composable
fun TransmitScreen(
    source: TxSourceFile,
    onClose: () -> Unit,
) {
    val palette = AirGapTheme.palette
    val context = LocalContext.current
    val activity = context as? Activity

    val encoder = remember(source) { FountainEncoder(source.packed.envelopeBytes, source.profile) }
    var currentFrame by remember {
        mutableStateOf<MatrixFrame?>(null)
    }
    var paused by remember { mutableStateOf(false) }
    var showHud by remember { mutableStateOf(true) }
    var frameIndex by remember { mutableStateOf(0) }
    var isSystematic by remember { mutableStateOf(true) }
    var actualFps by remember { mutableStateOf(0f) }
    var elapsedSec by remember { mutableStateOf(0f) }
    val startNs = remember { System.nanoTime() }

    // Keep screen awake and boost brightness to 100% while streaming.
    DisposableEffect(activity) {
        val window = activity?.window
        val prevBrightness = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window?.attributes = window?.attributes?.apply {
            screenBrightness = 1.0f
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.apply {
                screenBrightness = prevBrightness
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            if (frameIndex > 0) {
                val shortHash = source.packed.sha256.joinToString("") { "%02x".format(it) }.take(12).uppercase()
                TransferLog.record(
                    direction = TransferDirection.TX,
                    fileName = source.fileName,
                    payloadBytes = source.originalBytes.size,
                    sourceBlocks = encoder.sourceBlocks,
                    profile = source.profile,
                    framesSeen = frameIndex,
                    framesDropped = 0,
                    rsErrorsCorrected = 0,
                    overheadPercent = if (frameIndex > encoder.sourceBlocks) {
                        ((frameIndex - encoder.sourceBlocks).toFloat() / encoder.sourceBlocks) * 100f
                    } else {
                        0f
                    },
                    avgCalibration = null,
                    elapsedMs = elapsedMs,
                    sha256Short = shortHash,
                    encrypted = source.packed.encrypted,
                    compressed = source.packed.compressed,
                    verified = true,
                )
                AppState.refreshHistory()
            }
        }
    }

    // Precision frame loop encoding on Default dispatcher.
    LaunchedEffect(source, paused) {
        val frameIntervalNs = 1_000_000_000L / source.profile.targetFps.toLong()
        var fpsWinStart = System.nanoTime()
        var fpsWinCount = 0

        if (currentFrame == null) {
            val first = withContext(Dispatchers.Default) {
                val p = encoder.nextPacket()
                MatrixEncoder.encode(p, source.profile)
            }
            currentFrame = first
            isSystematic = first.systematic
            frameIndex = 1
        }

        while (!paused) {
            val loopStart = System.nanoTime()
            val next = withContext(Dispatchers.Default) {
                val p = encoder.nextPacket()
                MatrixEncoder.encode(p, source.profile)
            }
            currentFrame = next
            isSystematic = next.systematic
            frameIndex++
            fpsWinCount++

            val now = System.nanoTime()
            elapsedSec = (now - startNs) / 1_000_000_000f
            val winElapsed = now - fpsWinStart
            if (winElapsed >= 500_000_000L) {
                actualFps = (fpsWinCount * 1_000_000_000f) / winElapsed.toFloat()
                fpsWinCount = 0
                fpsWinStart = now
            }

            val usedMs = (now - loopStart) / 1_000_000L
            val targetMs = frameIntervalNs / 1_000_000L
            val sleepMs = (targetMs - usedMs).coerceAtLeast(1L)
            delay(sleepMs)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D14))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { showHud = !showHud },
    ) {
        // Centered high-contrast optical matrix with pure white quiet zone
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            currentFrame?.let { frame ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(ColorPalette.QUIET_WHITE),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                ) {
                    val totalCells = frame.gridSize + MatrixLayout.QUIET_ZONE_CELLS * 2
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val side = size.minDimension
                        val cellSize = side / totalCells.toFloat()
                        val ox = (size.width - side) * 0.5f + MatrixLayout.QUIET_ZONE_CELLS * cellSize
                        val oy = (size.height - side) * 0.5f + MatrixLayout.QUIET_ZONE_CELLS * cellSize
                        val g = frame.gridSize
                        val cells = frame.cellsArgb

                        for (y in 0 until g) {
                            val top = floor(oy + y * cellSize)
                            val bottom = ceil(oy + (y + 1) * cellSize)
                            val h = (bottom - top).coerceAtLeast(1f)
                            val rowOff = y * g
                            for (x in 0 until g) {
                                val argb = cells[rowOff + x]
                                if (argb == ColorPalette.QUIET_WHITE) continue
                                val left = floor(ox + x * cellSize)
                                val right = ceil(ox + (x + 1) * cellSize)
                                drawRect(
                                    color = Color(argb),
                                    topLeft = Offset(left, top),
                                    size = Size((right - left).coerceAtLeast(1f), h),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Toggleable telemetry HUD
        if (showHud) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onClose,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color(0xFF1A2030),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatBytes(source.originalBytes.size)} · K=${encoder.sourceBlocks} · ${source.profile.name}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFFA8B3C9),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        paused -> Color(0xFF4A3818)
                        isSystematic -> palette.accent.copy(alpha = 0.25f)
                        else -> Color(0xFF123F2E)
                    },
                ) {
                    Text(
                        text = stringResource(
                            when {
                                paused -> R.string.tx_phase_paused
                                isSystematic -> R.string.tx_phase_systematic
                                else -> R.string.tx_phase_fountain
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = when {
                            paused -> Color(0xFFFFCF7D)
                            isSystematic -> Color(0xFFA6B2FF)
                            else -> Color(0xFF6CE5AE)
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF151B28),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "Frame #$frameIndex · ${String.format("%.1f", actualFps)} FPS",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                color = Color.White,
                            )
                            Text(
                                text = "Loop ${formatDuration(elapsedSec)} · ${if (source.packed.encrypted) "AES-256" else "Plain"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFF9AA6BF),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { paused = !paused },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = palette.accent,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = stringResource(
                                    if (paused) R.string.action_resume else R.string.action_pause,
                                ),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.tx_hint_tap_hud),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF7B879E),
                )
            }
        }
    }
}
