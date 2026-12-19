package com.karuhundeveloper.cameratransfer.camera

import androidx.camera.core.ImageProxy
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Zero-ARGB-Bitmap YUV_420_888 frame accessor for CameraX ImageAnalysis.
 *
 * Builds a compact rotated luminance plane [luma] (max side <= 640 px) for fast finder detection,
 * while reading exact U/V chroma lazily via [sampleRgb] only at calibrated patch & cell centers.
 */
class YuvFrameSampler {
    var width: Int = 0
        private set
    var height: Int = 0
        private set
    var luma: ByteArray = ByteArray(0)
        private set

    private var srcW: Int = 0
    private var srcH: Int = 0
    private var rotDeg: Int = 0
    private var scale: Float = 1f

    private var yBuf: ByteArray = ByteArray(0)
    private var uBuf: ByteArray = ByteArray(0)
    private var vBuf: ByteArray = ByteArray(0)
    private var yRowStride: Int = 0
    private var yPixelStride: Int = 1
    private var uRowStride: Int = 0
    private var uPixelStride: Int = 1
    private var vRowStride: Int = 0
    private var vPixelStride: Int = 1

    fun load(image: ImageProxy, maxDim: Int = 640): Boolean {
        if (image.planes.size < 3) return false
        srcW = image.width
        srcH = image.height
        rotDeg = ((image.imageInfo.rotationDegrees % 360) + 360) % 360

        val outW = if (rotDeg == 90 || rotDeg == 270) srcH else srcW
        val outH = if (rotDeg == 90 || rotDeg == 270) srcW else srcH
        val s = max(1f, max(outW, outH).toFloat() / maxDim.toFloat())
        scale = s
        width = max(1, (outW / s).roundToInt())
        height = max(1, (outH / s).roundToInt())

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        yRowStride = yPlane.rowStride
        yPixelStride = yPlane.pixelStride
        uRowStride = uPlane.rowStride
        uPixelStride = uPlane.pixelStride
        vRowStride = vPlane.rowStride
        vPixelStride = vPlane.pixelStride

        yBuf = copyPlane(yPlane.buffer, yBuf)
        uBuf = copyPlane(uPlane.buffer, uBuf)
        vBuf = copyPlane(vPlane.buffer, vBuf)

        val lumaSize = width * height
        if (luma.size < lumaSize) luma = ByteArray(lumaSize)

        for (dy in 0 until height) {
            val rowOff = dy * width
            val fy = dy * scale
            for (dx in 0 until width) {
                val fx = dx * scale
                val sx = mapToSrcX(fx, fy).coerceIn(0, srcW - 1)
                val sy = mapToSrcY(fx, fy).coerceIn(0, srcH - 1)
                luma[rowOff + dx] = yBuf[sy * yRowStride + sx * yPixelStride]
            }
        }
        return true
    }

    /** Samples full-resolution RGB (0..255) at rotated downscaled coordinates (x, y). */
    fun sampleRgb(x: Float, y: Float, out: FloatArray) {
        val fx = x * scale
        val fy = y * scale
        val sx = mapToSrcX(fx, fy).coerceIn(0, srcW - 1)
        val sy = mapToSrcY(fx, fy).coerceIn(0, srcH - 1)

        val yIdx = sy * yRowStride + sx * yPixelStride
        val uvx = sx ushr 1
        val uvy = sy ushr 1
        val uIdx = (uvy * uRowStride + uvx * uPixelStride).coerceIn(0, uBuf.lastIndex)
        val vIdx = (uvy * vRowStride + uvx * vPixelStride).coerceIn(0, vBuf.lastIndex)

        val yy = (yBuf[yIdx].toInt() and 0xFF).toFloat()
        val uu = (uBuf[uIdx].toInt() and 0xFF).toFloat() - 128f
        val vv = (vBuf[vIdx].toInt() and 0xFF).toFloat() - 128f

        // ITU-R BT.601 full-range YUV -> RGB
        out[0] = (yy + 1.402f * vv).coerceIn(0f, 255f)
        out[1] = (yy - 0.344136f * uu - 0.714136f * vv).coerceIn(0f, 255f)
        out[2] = (yy + 1.772f * uu).coerceIn(0f, 255f)
    }

    private fun mapToSrcX(dx: Float, dy: Float): Int = when (rotDeg) {
        90 -> dy.toInt()
        180 -> (srcW - 1 - dx.toInt())
        270 -> (srcW - 1 - dy.toInt())
        else -> dx.toInt()
    }

    private fun mapToSrcY(dx: Float, dy: Float): Int = when (rotDeg) {
        90 -> (srcH - 1 - dx.toInt())
        180 -> (srcH - 1 - dy.toInt())
        270 -> dx.toInt()
        else -> dy.toInt()
    }

    private fun copyPlane(src: java.nio.ByteBuffer, reuse: ByteArray): ByteArray {
        val dup = src.duplicate()
        dup.rewind()
        val needed = dup.remaining()
        val target = if (reuse.size >= needed) reuse else ByteArray(needed)
        dup.get(target, 0, needed)
        return target
    }
}
