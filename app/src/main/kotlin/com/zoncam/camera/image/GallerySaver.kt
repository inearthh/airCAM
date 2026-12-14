package com.zoncam.camera.image

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedMediaResult(
    val uri: Uri?,
    val displayName: String,
    val locationLabel: String,
    val sizeBytes: Long,
)

object GallerySaver {

    fun getShareUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun shareImage(context: Context, file: File, mimeType: String) {
        val uri = getShareUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share photo"))
    }

    fun generateTimestampName(prefix: String, extension: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${prefix}_$stamp.$extension"
    }

    suspend fun saveImageToGallery(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String = "image/jpeg",
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/airCAM")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore image entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Failed to write image stream")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                SavedMediaResult(
                    uri = uri,
                    displayName = displayName,
                    locationLabel = "Pictures/airCAM/$displayName",
                    sizeBytes = sourceFile.length(),
                )
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "airCAM",
            ).apply { mkdirs() }
            val target = File(dir, displayName)
            sourceFile.copyTo(target, overwrite = true)
            MediaScannerConnection.scanFile(
                context,
                arrayOf(target.absolutePath),
                arrayOf(mimeType),
                null,
            )
            SavedMediaResult(
                uri = Uri.fromFile(target),
                displayName = displayName,
                locationLabel = "Pictures/airCAM/$displayName",
                sizeBytes = target.length(),
            )
        }
    }

    suspend fun saveBytesToMediaOrDownloads(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        val isImage = mimeType.startsWith("image/", ignoreCase = true) ||
            fileName.endsWith(".jpg", true) ||
            fileName.endsWith(".jpeg", true) ||
            fileName.endsWith(".png", true) ||
            fileName.endsWith(".webp", true)

        if (isImage) {
            val temp = ImageProcessor.createWorkingFile(context, "zon_dl", fileName.substringAfterLast('.', "jpg"))
            try {
                FileOutputStream(temp).use { it.write(bytes) }
                val effectiveMime = when {
                    mimeType.startsWith("image/") -> mimeType
                    fileName.endsWith(".png", true) -> "image/png"
                    fileName.endsWith(".webp", true) -> "image/webp"
                    else -> "image/jpeg"
                }
                return@withContext saveImageToGallery(context, temp, fileName, effectiveMime)
            } finally {
                temp.delete()
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/airCAM")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore download entry")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: error("Failed to write download stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                SavedMediaResult(
                    uri = uri,
                    displayName = fileName,
                    locationLabel = "Downloads/airCAM/$fileName",
                    sizeBytes = bytes.size.toLong(),
                )
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "airCAM",
            ).apply { mkdirs() }
            val target = File(dir, fileName)
            FileOutputStream(target).use { it.write(bytes) }
            SavedMediaResult(
                uri = Uri.fromFile(target),
                displayName = fileName,
                locationLabel = "Downloads/airCAM/$fileName",
                sizeBytes = bytes.size.toLong(),
            )
        }
    }
}
