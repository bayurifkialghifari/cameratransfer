package com.karuhundeveloper.cameratransfer.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.karuhundeveloper.cameratransfer.R
import com.karuhundeveloper.cameratransfer.ui.theme.AirGapTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class PreviewKind {
    IMAGE,
    VIDEO,
    TEXT,
    NONE,
}

private const val MAX_PREVIEW_TEXT_BYTES = 8 * 1024
private const val MAX_IMAGE_DIM = 1280

private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif")
private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "3gp", "m4v")
private val TEXT_EXTS = setOf(
    "txt", "md", "json", "xml", "csv", "tsv", "yaml", "yml", "toml", "ini", "conf",
    "cfg", "log", "env", "properties", "kt", "java", "py", "js", "ts", "jsx", "tsx",
    "html", "css", "sh", "bat", "ps1", "sql", "c", "cpp", "h", "rs", "go", "svg",
)

fun detectPreviewKind(fileName: String, mimeType: String, bytes: ByteArray): PreviewKind {
    val mime = mimeType.lowercase(Locale.US)
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)

    if (mime.startsWith("image/") || ext in IMAGE_EXTS) return PreviewKind.IMAGE
    if (mime.startsWith("video/") || ext in VIDEO_EXTS) return PreviewKind.VIDEO
    if (mime.startsWith("text/") ||
        mime == "application/json" ||
        mime == "application/xml" ||
        mime == "application/javascript" ||
        ext in TEXT_EXTS
    ) {
        return PreviewKind.TEXT
    }
    if (looksLikeUtf8Text(bytes)) return PreviewKind.TEXT
    return PreviewKind.NONE
}

private fun looksLikeUtf8Text(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    val checkLen = minOf(bytes.size, 512)
    var controlCount = 0
    for (i in 0 until checkLen) {
        val b = bytes[i].toInt() and 0xFF
        if (b == 0) return false
        if (b < 0x09 || (b in 0x0E..0x1F)) controlCount++
    }
    return controlCount == 0
}

/**
 * Inline privacy-safe preview rendered strictly from in-memory bytes (or an ephemeral
 * cache file for video playback that is deleted immediately when disposed).
 */
@Composable
fun ReceivedFilePreview(
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
    modifier: Modifier = Modifier,
) {
    val kind = remember(fileName, mimeType, bytes.size) {
        detectPreviewKind(fileName, mimeType, bytes)
    }
    if (kind == PreviewKind.NONE) return

    val palette = AirGapTheme.palette
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.preview_label),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.muted,
        )
        Spacer(modifier = Modifier.height(6.dp))

        when (kind) {
            PreviewKind.IMAGE -> ImagePreviewBox(bytes = bytes)
            PreviewKind.VIDEO -> VideoPreviewBox(fileName = fileName, bytes = bytes)
            PreviewKind.TEXT -> TextPreviewBox(bytes = bytes)
            PreviewKind.NONE -> Unit
        }
    }
}

@Composable
private fun ImagePreviewBox(bytes: ByteArray) {
    val palette = AirGapTheme.palette
    var bitmap by remember(bytes) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(bytes) { mutableStateOf(false) }

    LaunchedEffect(bytes) {
        val decoded = withContext(Dispatchers.Default) { decodeSampledBitmap(bytes, MAX_IMAGE_DIM) }
        if (decoded != null) bitmap = decoded else failed = true
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF101114),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val bmp = bitmap
        when {
            bmp != null -> Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 260.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            failed -> Box(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.preview_unavailable),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.muted,
                )
            }
            else -> Box(modifier = Modifier.fillMaxWidth().height(120.dp))
        }
    }
}

@Composable
private fun VideoPreviewBox(fileName: String, bytes: ByteArray) {
    val context = LocalContext.current
    val palette = AirGapTheme.palette
    val ext = fileName.substringAfterLast('.', "mp4").lowercase(Locale.US)
        .filter { it.isLetterOrDigit() }.ifBlank { "mp4" }

    val tempFile = remember(bytes, ext) {
        runCatching {
            val f = File.createTempFile("cameratransfer_preview_", ".$ext", context.cacheDir)
            f.writeBytes(bytes)
            f
        }.getOrNull()
    }

    DisposableEffect(tempFile) {
        onDispose {
            runCatching { tempFile?.delete() }
        }
    }

    if (tempFile == null) {
        Text(
            text = stringResource(R.string.preview_unavailable),
            style = MaterialTheme.typography.labelMedium,
            color = palette.muted,
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setVideoURI(Uri.fromFile(tempFile))
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        start()
                    }
                }
            },
            onRelease = { view ->
                runCatching { view.stopPlayback() }
            },
            modifier = Modifier.fillMaxWidth().height(220.dp),
        )
    }
}

@Composable
private fun TextPreviewBox(bytes: ByteArray) {
    val palette = AirGapTheme.palette
    val truncated = bytes.size > MAX_PREVIEW_TEXT_BYTES
    val previewText = remember(bytes) {
        val len = minOf(bytes.size, MAX_PREVIEW_TEXT_BYTES)
        String(bytes, 0, len, Charsets.UTF_8)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.surfaceMuted,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                SelectionContainer {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = palette.text,
                    )
                }
            }
            if (truncated) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.preview_truncated),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                )
            }
        }
    }
}

private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}.getOrNull()
