package com.karuhundeveloper.cameratransfer.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.camera.OpticalFrameAnalyzer
import com.karuhundeveloper.cameratransfer.codec.TransferProfile
import com.karuhundeveloper.cameratransfer.core.RxUiSnapshot
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import com.karuhundeveloper.cameratransfer.util.formatDuration
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Full-screen live CameraX optical receiver with real-time homography quad overlay,
 * live FPS/drop/calibration telemetry, and real Fountain Block Coverage Strip.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun ReceiveScreen(
    profile: TransferProfile,
    rx: RxUiSnapshot,
    hasCameraPermission: Boolean,
    onSelectProfile: (TransferProfile) -> Unit,
    onRequestPermission: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = AirGapTheme.palette
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    var torchOn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }

    // Keep screen on while scanning.
    DisposableEffect(context) {
        val window = (context as? ComponentActivity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = palette.accentSoft,
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.rx_permission_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.rx_permission_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.action_grant_camera))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onClose,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.surfaceMuted,
                        contentColor = palette.text,
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
        return
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        OpticalFrameAnalyzer(
            profile = profile,
            onCompleted = {
                view.post {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
            },
        )
    }

    DisposableEffect(Unit) {
        analyzer.profile = profile
        analyzer.resetSession()
        onDispose {
            analyzerExecutor.shutdownNow()
        }
    }

    DisposableEffect(profile) {
        if (analyzer.profile != profile) {
            analyzer.profile = profile
            analyzer.resetSession()
        }
        onDispose {}
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, hasCameraPermission) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return@DisposableEffect onDispose {}

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        cameraProviderFuture.addListener(
            {
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                    .also {
                        it.setAnalyzer(analyzerExecutor, analyzer)
                    }

                try {
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                    cameraRef = cam
                    previewView.setOnTouchListener { _, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(point).build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                        true
                    }
                } catch (_: Exception) {
                    // Camera unavailable on headless or locked devices.
                }
            },
            mainExecutor,
        )

        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
            cameraRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )

        // Real-time perspective quad overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val q = rx.quadNormalized
            if (q != null && q.size == 8) {
                val color = if (rx.calibrationConfidence >= 0.35f) {
                    Color(0xFF42E29C)
                } else {
                    Color(0xFFFFC95C)
                }
                val path = Path().apply {
                    moveTo(q[0] * w, q[1] * h)
                    lineTo(q[2] * w, q[3] * h)
                    lineTo(q[4] * w, q[5] * h)
                    lineTo(q[6] * w, q[7] * h)
                    close()
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                // Highlight TL corner anchor to show orientation lock
                drawCircle(
                    color = Color(0xFFF06A3E),
                    radius = 7.dp.toPx(),
                    center = Offset(q[0] * w, q[1] * h),
                )
            } else {
                // Subtle center guide brackets while searching
                val side = minOf(w, h) * 0.68f
                val left = (w - side) * 0.5f
                val top = (h - side) * 0.44f
                val right = left + side
                val bottom = top + side
                val arm = 28.dp.toPx()
                val guide = Path().apply {
                    moveTo(left, top + arm); lineTo(left, top); lineTo(left + arm, top)
                    moveTo(right - arm, top); lineTo(right, top); lineTo(right, top + arm)
                    moveTo(right, bottom - arm); lineTo(right, bottom); lineTo(right - arm, bottom)
                    moveTo(left + arm, bottom); lineTo(left, bottom); lineTo(left, bottom - arm)
                }
                drawPath(
                    path = guide,
                    color = Color.White.copy(alpha = 0.55f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        // Top HUD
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
                    containerColor = Color(0xB3111216),
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
            }

            Spacer(modifier = Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xB3111216),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (rx.locked) Color(0xFF42E29C) else Color(0xFFFFC95C)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (rx.locked) {
                            stringResource(R.string.rx_locked)
                        } else {
                            stringResource(R.string.rx_searching)
                        } + " · ${String.format("%.1f", rx.decodeFps)} FPS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            FilledTonalIconButton(
                onClick = {
                    val next = !torchOn
                    torchOn = next
                    cameraRef?.cameraControl?.enableTorch(next)
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (torchOn) palette.accent else Color(0xB3111216),
                    contentColor = Color.White,
                ),
            ) {
                Icon(
                    imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = stringResource(R.string.torch),
                )
            }
        }

        // Bottom live telemetry & real block coverage card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xE6111216),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .align(Alignment.BottomCenter),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                val prog = rx.progress
                if (prog == null) {
                    Text(
                        text = profileLabel(profile) + " · ${profile.gridSize}×${profile.gridSize} · ${profile.colorCount}c",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFFF59B7B),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.rx_aim_tip),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD6DEEE),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.rx_blocks_progress, prog.rank, prog.sourceBlocks),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White,
                        )
                        Text(
                            text = "${(prog.fraction * 100f).roundToInt()}% · ${formatDuration(rx.elapsedSec)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFF42E29C),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { prog.fraction.coerceIn(0f, 1f) },
                        color = Color(0xFFF06A3E),
                        trackColor = Color(0xFF262930),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    BlockCoverageStrip(blockStates = prog.blockStates)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.rx_stats_line,
                            rx.acceptedFrames,
                            rx.rsErrorsCorrected,
                            (rx.calibrationConfidence * 100f).roundToInt(),
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFFD6DEEE),
                    )
                    if (prog != null && prog.overheadRatio > 0f) {
                        Text(
                            text = stringResource(R.string.rx_overhead, prog.overheadRatio * 100f),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = Color(0xFFA0AEC8),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.rx_drop_breakdown,
                        rx.noQuadDrops,
                        rx.calibrationDrops,
                        rx.rsDrops,
                        rx.crcDrops,
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color(0xFF9699A1),
                )

                // Quick inline profile switcher so sender/receiver always match without leaving camera
                if (prog == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.rx_profile_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9699A1),
                        )
                        TransferProfile.entries.forEach { p ->
                            val selected = p == profile
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFFF06A3E) else Color(0xFF23252C),
                                modifier = Modifier.clickable { onSelectProfile(p) },
                            ) {
                                Text(
                                    text = profileLabel(p),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) Color(0xFF140B07) else Color(0xFFD6DEEE),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
