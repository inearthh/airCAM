package com.zoncam.camera.image

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

const val MIN_CROP_FRACTION = 0.08f
const val ZON_WEB_URL = "https://imagecompressor.11zon.com/en/image-compressor/"

enum class CropAspectRatio(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_FOUR("3:4", 3f / 4f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f),
    THREE_TWO("3:2", 3f / 2f),
}

enum class CropHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    TOP,
    RIGHT,
    BOTTOM,
    MOVE,
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    fun isFullImage(epsilon: Float = 0.002f): Boolean =
        left <= epsilon && top <= epsilon && right >= 1f - epsilon && bottom >= 1f - epsilon

    fun pixelWidth(imageWidth: Int): Int =
        (width * imageWidth).roundToInt().coerceIn(1, max(1, imageWidth))

    fun pixelHeight(imageHeight: Int): Int =
        (height * imageHeight).roundToInt().coerceIn(1, max(1, imageHeight))

    companion object {
        val Full = NormalizedCropRect(0f, 0f, 1f, 1f)
    }
}

enum class CompressMode(val label: String) {
    SLIDER("Slider (%)"),
    TARGET_KB("Target size (KB)"),
}

enum class OutputFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp"),
}

data class CompressionConfig(
    val mode: CompressMode = CompressMode.SLIDER,
    val compressionLevelPercent: Int = 60, // 11zon default: 60%, higher = smaller file
    val targetSizeKb: Int = 100,
    val format: OutputFormat = OutputFormat.JPEG,
    val maxDimensionPx: Int? = null,
)

/**
 * Fits a centered crop rectangle inside [0..1, 0..1] for the requested pixel [targetAspect]
 * while keeping pixel proportions accurate relative to [imageWidth] and [imageHeight].
 */
fun fitCropRectToAspect(
    current: NormalizedCropRect,
    targetAspect: Float?,
    imageWidth: Int,
    imageHeight: Int,
): NormalizedCropRect {
    if (targetAspect == null || imageWidth <= 0 || imageHeight <= 0) {
        return clampCropRect(current)
    }
    val imageAspect = imageWidth.toFloat() / imageHeight.toFloat()
    val normRatio = targetAspect / imageAspect

    val centerX = (current.left + current.right) * 0.5f
    val centerY = (current.top + current.bottom) * 0.5f

    var newW = current.width.coerceAtLeast(MIN_CROP_FRACTION)
    var newH = newW / normRatio
    if (newH > current.height) {
        newH = current.height.coerceAtLeast(MIN_CROP_FRACTION)
        newW = newH * normRatio
    }

    if (newW > 1f) {
        newW = 1f
        newH = newW / normRatio
    }
    if (newH > 1f) {
        newH = 1f
        newW = newH * normRatio
    }

    val halfW = newW * 0.5f
    val halfH = newH * 0.5f
    var left = centerX - halfW
    var top = centerY - halfH
    if (left < 0f) left = 0f
    if (top < 0f) top = 0f
    if (left + newW > 1f) left = (1f - newW).coerceAtLeast(0f)
    if (top + newH > 1f) top = (1f - newH).coerceAtLeast(0f)

    return NormalizedCropRect(
        left = left,
        top = top,
        right = (left + newW).coerceAtMost(1f),
        bottom = (top + newH).coerceAtMost(1f),
    )
}

fun clampCropRect(rect: NormalizedCropRect): NormalizedCropRect {
    val minSize = MIN_CROP_FRACTION
    var l = rect.left.coerceIn(0f, 1f - minSize)
    var t = rect.top.coerceIn(0f, 1f - minSize)
    var r = rect.right.coerceIn(l + minSize, 1f)
    var b = rect.bottom.coerceIn(t + minSize, 1f)
    if (r - l < minSize) {
        r = (l + minSize).coerceAtMost(1f)
        l = (r - minSize).coerceAtLeast(0f)
    }
    if (b - t < minSize) {
        b = (t + minSize).coerceAtMost(1f)
        t = (b - minSize).coerceAtLeast(0f)
    }
    return NormalizedCropRect(l, t, r, b)
}

/**
 * Updates [rect] from a normalized drag delta ([dx], [dy]) on [handle].
 */
fun updateCropRectByHandle(
    rect: NormalizedCropRect,
    handle: CropHandle,
    dx: Float,
    dy: Float,
    targetAspect: Float?,
    imageWidth: Int,
    imageHeight: Int,
): NormalizedCropRect {
    if (handle == CropHandle.MOVE) {
        val w = rect.width
        val h = rect.height
        val newLeft = (rect.left + dx).coerceIn(0f, (1f - w).coerceAtLeast(0f))
        val newTop = (rect.top + dy).coerceIn(0f, (1f - h).coerceAtLeast(0f))
        return NormalizedCropRect(newLeft, newTop, newLeft + w, newTop + h)
    }

    if (targetAspect == null || imageWidth <= 0 || imageHeight <= 0) {
        return when (handle) {
            CropHandle.TOP_LEFT -> NormalizedCropRect(
                left = (rect.left + dx).coerceIn(0f, rect.right - MIN_CROP_FRACTION),
                top = (rect.top + dy).coerceIn(0f, rect.bottom - MIN_CROP_FRACTION),
                right = rect.right,
                bottom = rect.bottom,
            )
            CropHandle.TOP_RIGHT -> NormalizedCropRect(
                left = rect.left,
                top = (rect.top + dy).coerceIn(0f, rect.bottom - MIN_CROP_FRACTION),
                right = (rect.right + dx).coerceIn(rect.left + MIN_CROP_FRACTION, 1f),
                bottom = rect.bottom,
            )
            CropHandle.BOTTOM_LEFT -> NormalizedCropRect(
                left = (rect.left + dx).coerceIn(0f, rect.right - MIN_CROP_FRACTION),
                top = rect.top,
                right = rect.right,
                bottom = (rect.bottom + dy).coerceIn(rect.top + MIN_CROP_FRACTION, 1f),
            )
            CropHandle.BOTTOM_RIGHT -> NormalizedCropRect(
                left = rect.left,
                top = rect.top,
                right = (rect.right + dx).coerceIn(rect.left + MIN_CROP_FRACTION, 1f),
                bottom = (rect.bottom + dy).coerceIn(rect.top + MIN_CROP_FRACTION, 1f),
            )
            CropHandle.LEFT -> rect.copy(
                left = (rect.left + dx).coerceIn(0f, rect.right - MIN_CROP_FRACTION),
            )
            CropHandle.RIGHT -> rect.copy(
                right = (rect.right + dx).coerceIn(rect.left + MIN_CROP_FRACTION, 1f),
            )
            CropHandle.TOP -> rect.copy(
                top = (rect.top + dy).coerceIn(0f, rect.bottom - MIN_CROP_FRACTION),
            )
            CropHandle.BOTTOM -> rect.copy(
                bottom = (rect.bottom + dy).coerceIn(rect.top + MIN_CROP_FRACTION, 1f),
            )
            CropHandle.MOVE -> rect
        }
    }

    val imageAspect = imageWidth.toFloat() / imageHeight.toFloat()
    val normRatio = targetAspect / imageAspect

    val minW = max(MIN_CROP_FRACTION, MIN_CROP_FRACTION * normRatio)
    val minH = minW / normRatio

    return when (handle) {
        CropHandle.BOTTOM_RIGHT -> {
            val maxW = min(1f - rect.left, (1f - rect.top) * normRatio)
            val desiredW = if (abs(dx) >= abs(dy) * normRatio) {
                rect.width + dx
            } else {
                (rect.height + dy) * normRatio
            }.coerceIn(minW.coerceAtMost(maxW), maxW)
            val desiredH = desiredW / normRatio
            NormalizedCropRect(rect.left, rect.top, rect.left + desiredW, rect.top + desiredH)
        }
        CropHandle.BOTTOM_LEFT -> {
            val maxW = min(rect.right, (1f - rect.top) * normRatio)
            val desiredW = if (abs(dx) >= abs(dy) * normRatio) {
                rect.width - dx
            } else {
                (rect.height + dy) * normRatio
            }.coerceIn(minW.coerceAtMost(maxW), maxW)
            val desiredH = desiredW / normRatio
            NormalizedCropRect(rect.right - desiredW, rect.top, rect.right, rect.top + desiredH)
        }
        CropHandle.TOP_RIGHT -> {
            val maxW = min(1f - rect.left, rect.bottom * normRatio)
            val desiredW = if (abs(dx) >= abs(dy) * normRatio) {
                rect.width + dx
            } else {
                (rect.height - dy) * normRatio
            }.coerceIn(minW.coerceAtMost(maxW), maxW)
            val desiredH = desiredW / normRatio
            NormalizedCropRect(rect.left, rect.bottom - desiredH, rect.left + desiredW, rect.bottom)
        }
        CropHandle.TOP_LEFT -> {
            val maxW = min(rect.right, rect.bottom * normRatio)
            val desiredW = if (abs(dx) >= abs(dy) * normRatio) {
                rect.width - dx
            } else {
                (rect.height - dy) * normRatio
            }.coerceIn(minW.coerceAtMost(maxW), maxW)
            val desiredH = desiredW / normRatio
            NormalizedCropRect(rect.right - desiredW, rect.bottom - desiredH, rect.right, rect.bottom)
        }
        CropHandle.RIGHT -> {
            val centerY = (rect.top + rect.bottom) * 0.5f
            val maxHalfH = min(centerY, 1f - centerY)
            val maxW = min(1f - rect.left, maxHalfH * 2f * normRatio)
            val w = (rect.width + dx).coerceIn(minW.coerceAtMost(maxW), maxW)
            val h = w / normRatio
            NormalizedCropRect(rect.left, centerY - h * 0.5f, rect.left + w, centerY + h * 0.5f)
        }
        CropHandle.LEFT -> {
            val centerY = (rect.top + rect.bottom) * 0.5f
            val maxHalfH = min(centerY, 1f - centerY)
            val maxW = min(rect.right, maxHalfH * 2f * normRatio)
            val w = (rect.width - dx).coerceIn(minW.coerceAtMost(maxW), maxW)
            val h = w / normRatio
            NormalizedCropRect(rect.right - w, centerY - h * 0.5f, rect.right, centerY + h * 0.5f)
        }
        CropHandle.BOTTOM -> {
            val centerX = (rect.left + rect.right) * 0.5f
            val maxHalfW = min(centerX, 1f - centerX)
            val maxH = min(1f - rect.top, (maxHalfW * 2f) / normRatio)
            val h = (rect.height + dy).coerceIn(minH.coerceAtMost(maxH), maxH)
            val w = h * normRatio
            NormalizedCropRect(centerX - w * 0.5f, rect.top, centerX + w * 0.5f, rect.top + h)
        }
        CropHandle.TOP -> {
            val centerX = (rect.left + rect.right) * 0.5f
            val maxHalfW = min(centerX, 1f - centerX)
            val maxH = min(rect.bottom, (maxHalfW * 2f) / normRatio)
            val h = (rect.height - dy).coerceIn(minH.coerceAtMost(maxH), maxH)
            val w = h * normRatio
            NormalizedCropRect(centerX - w * 0.5f, rect.bottom - h, centerX + w * 0.5f, rect.bottom)
        }
        CropHandle.MOVE -> rect
    }
}

/**
 * Maps 11zon's Compression Level (1%..100%, where higher % compresses more)
 * to Android JPEG/WebP encode quality (8..98).
 */
fun sliderLevelToQuality(compressionPercent: Int): Int {
    val clamped = compressionPercent.coerceIn(1, 100)
    return (100f - (clamped * 0.90f)).roundToInt().coerceIn(8, 98)
}

fun computeReductionPercent(originalBytes: Long, compressedBytes: Long): Int {
    if (originalBytes <= 0L) return 0
    val saved = ((originalBytes - compressedBytes) * 100.0 / originalBytes).roundToInt()
    return saved.coerceIn(-999, 99)
}

fun formatFileSize(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 100L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L -> "${(bytes / 1024.0).roundToInt()} KB"
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
