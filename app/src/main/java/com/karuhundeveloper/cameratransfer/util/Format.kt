package com.karuhundeveloper.cameratransfer.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Int): String = formatBytes(bytes.toLong())

fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}

fun formatDuration(seconds: Float): String {
    val s = seconds.coerceAtLeast(0f)
    return if (s < 60f) {
        String.format(Locale.US, "%.1fs", s)
    } else {
        val mins = (s / 60f).toInt()
        val rem = (s - mins * 60f).toInt()
        String.format(Locale.US, "%dm %02ds", mins, rem)
    }
}

fun formatRate(bytesPerSec: Float): String = when {
    bytesPerSec < 1024f -> String.format(Locale.US, "%.0f B/s", bytesPerSec)
    else -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024f)
}

fun formatTime(timestampMs: Long): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}
