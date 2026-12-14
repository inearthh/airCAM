package com.zoncam.camera.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class ImageInfo(
    val file: File,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String = "image/jpeg",
)

data class CompressionResult(
    val outputFile: File,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val qualityUsed: Int,
    val format: OutputFormat,
    val wasDownscaledToFitTarget: Boolean,
)

object ImageProcessor {

    fun createWorkingFile(context: Context, prefix: String, ext: String = "jpg"): File {
        val dir = File(context.cacheDir, "aircam_work").apply { mkdirs() }
        return File(dir, "${prefix}_${System.currentTimeMillis()}.$ext")
    }

    /**
     * Reads EXIF orientation of [rawFile] and bakes orientation directly into pixel data
     * if needed, so CameraX captures, Crop canvas, and 11zon WebView agree 100% on orientation.
     */
    suspend fun normalizeCapturedPhoto(rawFile: File, destFile: File): ImageInfo =
        withContext(Dispatchers.IO) {
            val exif = ExifInterface(rawFile.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )

            if (orientation == ExifInterface.ORIENTATION_NORMAL ||
                orientation == ExifInterface.ORIENTATION_UNDEFINED
            ) {
                rawFile.copyTo(destFile, overwrite = true)
                val bounds = readImageBounds(destFile)
                return@withContext ImageInfo(
                    file = destFile,
                    width = bounds.first,
                    height = bounds.second,
                    sizeBytes = destFile.length(),
                )
            }

            val bitmap = BitmapFactory.decodeFile(rawFile.absolutePath)
                ?: error("Failed to decode captured image")
            val rotated = applyExifOrientation(bitmap, orientation)
            if (rotated !== bitmap) {
                bitmap.recycle()
            }
            try {
                FileOutputStream(destFile).use { out ->
                    rotated.compress(Bitmap.CompressFormat.JPEG, 98, out)
                }
                ImageInfo(
                    file = destFile,
                    width = rotated.width,
                    height = rotated.height,
                    sizeBytes = destFile.length(),
                )
            } finally {
                rotated.recycle()
            }
        }

    /**
     * Copies a gallery-picked [uri] into app working cache and normalizes EXIF orientation.
     */
    suspend fun importFromUri(context: Context, uri: Uri, destFile: File): ImageInfo =
        withContext(Dispatchers.IO) {
            val tempRaw = createWorkingFile(context, "import_raw", "img")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempRaw).use { output ->
                        input.copyTo(output)
                    }
                } ?: error("Could not read selected image")
                normalizeCapturedPhoto(tempRaw, destFile)
            } finally {
                tempRaw.delete()
            }
        }

    suspend fun loadPreviewBitmap(file: File, maxDimension: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@withContext null

            var inSample = 1
            val longest = max(opts.outWidth, opts.outHeight)
            while (longest / inSample > maxDimension * 2) {
                inSample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@withContext null
            val exif = runCatching { ExifInterface(file.absolutePath) }.getOrNull()
            val orientation = exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            ) ?: ExifInterface.ORIENTATION_NORMAL
            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) {
                decoded.recycle()
            }
            oriented
        }

    suspend fun cropAndTransformImage(
        sourceFile: File,
        cropRect: NormalizedCropRect,
        rotationQuarterTurns: Int,
        flipHorizontal: Boolean,
        destFile: File,
    ): ImageInfo = withContext(Dispatchers.Default) {
        val raw = BitmapFactory.decodeFile(sourceFile.absolutePath)
            ?: error("Unable to decode image for cropping")

        val exif = runCatching { ExifInterface(sourceFile.absolutePath) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        ) ?: ExifInterface.ORIENTATION_NORMAL

        val base = applyExifOrientation(raw, orientation)
        if (base !== raw) raw.recycle()

        val transformed: Bitmap = if ((rotationQuarterTurns % 4) != 0 || flipHorizontal) {
            val matrix = Matrix().apply {
                if (flipHorizontal) postScale(-1f, 1f)
                val deg = ((rotationQuarterTurns % 4) + 4) % 4 * 90f
                if (deg != 0f) postRotate(deg)
            }
            Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true).also {
                if (it !== base) base.recycle()
            }
        } else {
            base
        }

        val leftPx = (cropRect.left * transformed.width).roundToInt().coerceIn(0, transformed.width - 1)
        val topPx = (cropRect.top * transformed.height).roundToInt().coerceIn(0, transformed.height - 1)
        val rightPx = (cropRect.right * transformed.width).roundToInt().coerceIn(leftPx + 1, transformed.width)
        val bottomPx = (cropRect.bottom * transformed.height).roundToInt().coerceIn(topPx + 1, transformed.height)
        val cropW = (rightPx - leftPx).coerceAtLeast(1)
        val cropH = (bottomPx - topPx).coerceAtLeast(1)

        val cropped = Bitmap.createBitmap(transformed, leftPx, topPx, cropW, cropH)
        if (cropped !== transformed) {
            transformed.recycle()
        }

        try {
            FileOutputStream(destFile).use { out ->
                cropped.compress(Bitmap.CompressFormat.JPEG, 98, out)
            }
            ImageInfo(
                file = destFile,
                width = cropped.width,
                height = cropped.height,
                sizeBytes = destFile.length(),
                mimeType = "image/jpeg",
            )
        } finally {
            cropped.recycle()
        }
    }

    suspend fun compressImage(
        sourceFile: File,
        config: CompressionConfig,
        destFile: File,
    ): CompressionResult = withContext(Dispatchers.Default) {
        val raw = BitmapFactory.decodeFile(sourceFile.absolutePath)
            ?: error("Unable to decode image for compression")

        val exif = runCatching { ExifInterface(sourceFile.absolutePath) }.getOrNull()
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        ) ?: ExifInterface.ORIENTATION_NORMAL

        val oriented = applyExifOrientation(raw, orientation)
        if (oriented !== raw) raw.recycle()

        var workingBitmap = downscaleIfNeeded(oriented, config.maxDimensionPx)
        if (workingBitmap !== oriented) {
            oriented.recycle()
        }

        val compressFormat = config.format.toBitmapFormat()
        var qualityUsed = 100
        var wasDownscaledForTarget = false

        try {
            val encodedBytes: ByteArray = when {
                config.mode == CompressMode.SLIDER || config.format == OutputFormat.PNG -> {
                    if (config.mode == CompressMode.TARGET_KB && config.format == OutputFormat.PNG) {
                        val targetBytes = config.targetSizeKb.coerceAtLeast(5) * 1024L
                        var bytes = encodeToBytes(workingBitmap, compressFormat, 100)
                        while (bytes.size > targetBytes &&
                            workingBitmap.width > 120 &&
                            workingBitmap.height > 120
                        ) {
                            wasDownscaledForTarget = true
                            val nextW = (workingBitmap.width * 0.80f).roundToInt().coerceAtLeast(64)
                            val nextH = (workingBitmap.height * 0.80f).roundToInt().coerceAtLeast(64)
                            val scaled = Bitmap.createScaledBitmap(workingBitmap, nextW, nextH, true)
                            if (scaled !== workingBitmap) workingBitmap.recycle()
                            workingBitmap = scaled
                            bytes = encodeToBytes(workingBitmap, compressFormat, 100)
                        }
                        bytes
                    } else {
                        qualityUsed = if (config.format == OutputFormat.PNG) {
                            100
                        } else {
                            sliderLevelToQuality(config.compressionLevelPercent)
                        }
                        encodeToBytes(workingBitmap, compressFormat, qualityUsed)
                    }
                }
                else -> {
                    // Target KB mode for lossy JPEG / WEBP: binary search quality, downscale only if needed
                    val targetBytes = config.targetSizeKb.coerceAtLeast(5) * 1024L
                    var bestBytes: ByteArray? = null
                    var bestQuality = 85

                    var attempt = 0
                    while (attempt < 5) {
                        var low = 8
                        var high = 96
                        var foundWithinTarget: ByteArray? = null
                        var foundQuality = low

                        while (low <= high) {
                            val mid = (low + high) / 2
                            val candidate = encodeToBytes(workingBitmap, compressFormat, mid)
                            if (candidate.size <= targetBytes) {
                                foundWithinTarget = candidate
                                foundQuality = mid
                                low = mid + 1
                            } else {
                                high = mid - 1
                            }
                        }

                        if (foundWithinTarget != null) {
                            bestBytes = foundWithinTarget
                            bestQuality = foundQuality
                            break
                        }

                        // Even at quality 8 it exceeded targetBytes -> gently downscale & retry
                        val minCandidate = encodeToBytes(workingBitmap, compressFormat, 8)
                        bestBytes = minCandidate
                        bestQuality = 8

                        if (workingBitmap.width <= 160 || workingBitmap.height <= 160) {
                            break
                        }
                        wasDownscaledForTarget = true
                        val nextW = (workingBitmap.width * 0.78f).roundToInt().coerceAtLeast(80)
                        val nextH = (workingBitmap.height * 0.78f).roundToInt().coerceAtLeast(80)
                        val scaled = Bitmap.createScaledBitmap(workingBitmap, nextW, nextH, true)
                        if (scaled !== workingBitmap) workingBitmap.recycle()
                        workingBitmap = scaled
                        attempt++
                    }

                    qualityUsed = bestQuality
                    bestBytes ?: encodeToBytes(workingBitmap, compressFormat, 80)
                }
            }

            FileOutputStream(destFile).use { out ->
                out.write(encodedBytes)
            }

            CompressionResult(
                outputFile = destFile,
                width = workingBitmap.width,
                height = workingBitmap.height,
                sizeBytes = destFile.length(),
                qualityUsed = qualityUsed,
                format = config.format,
                wasDownscaledToFitTarget = wasDownscaledForTarget,
            )
        } finally {
            workingBitmap.recycle()
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDimensionPx: Int?): Bitmap {
        if (maxDimensionPx == null || maxDimensionPx <= 0) return bitmap
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDimensionPx) return bitmap
        val scale = maxDimensionPx.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun encodeToBytes(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        quality: Int,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality.coerceIn(1, 100), baos)
        return baos.toByteArray()
    }

    private fun OutputFormat.toBitmapFormat(): Bitmap.CompressFormat = when (this) {
        OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
        OutputFormat.PNG -> Bitmap.CompressFormat.PNG
        OutputFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
    }

    fun readImageBounds(file: File): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth.coerceAtLeast(1) to opts.outHeight.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
