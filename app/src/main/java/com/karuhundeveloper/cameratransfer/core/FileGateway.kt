package com.karuhundeveloper.cameratransfer.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/**
 * Storage Access Framework helper — reads and writes user-selected files with zero broad
 * storage permissions.
 */
object FileGateway {
    // Soft cap (~1.5 MB) to keep in-memory optical streaming smooth and prevent OOM on older devices.
    const val MAX_RECOMMENDED_BYTES = 256 * 1024
    const val HARD_MAX_BYTES = 1_536 * 1024

    data class ReadFile(
        val fileName: String,
        val mimeType: String,
        val bytes: ByteArray,
    )

    fun read(context: Context, uri: Uri): Result<ReadFile> = runCatching {
        val resolver = context.contentResolver
        var displayName = "airgap_file.bin"
        var declaredSize = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        declaredSize = cursor.getLong(sizeIdx)
                    }
                }
            }

        if (declaredSize > HARD_MAX_BYTES) {
            error("File exceeds 1.5 MB optical session limit")
        }

        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val bytes = resolver.openInputStream(uri)?.use { stream ->
            val out = stream.readBytes()
            if (out.size > HARD_MAX_BYTES) error("File exceeds 1.5 MB optical session limit")
            out
        } ?: error("Could not read selected file")

        if (bytes.isEmpty()) error("Selected file is empty")
        ReadFile(displayName, mime, bytes)
    }

    fun write(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(bytes)
            stream.flush()
        } ?: error("Could not open destination for writing")
    }
}
