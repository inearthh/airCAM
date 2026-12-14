package com.zoncam.camera

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zoncam.camera.image.CompressionConfig
import com.zoncam.camera.image.CompressionResult
import com.zoncam.camera.image.GallerySaver
import com.zoncam.camera.image.ImageInfo
import com.zoncam.camera.image.ImageProcessor
import com.zoncam.camera.image.NormalizedCropRect
import com.zoncam.camera.image.SavedMediaResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

@Immutable
data class PhotoSessionUiState(
    val originalPhoto: ImageInfo? = null,
    val workingPhoto: ImageInfo? = null,
    val hasCropped: Boolean = false,
    val lastCompressionResult: CompressionResult? = null,
    val lastSavedMedia: SavedMediaResult? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class PhotoSessionViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PhotoSessionUiState())
    val uiState: StateFlow<PhotoSessionUiState> = _uiState.asStateFlow()

    fun setCapturedPhoto(context: Context, rawFile: File, onReady: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val dest = ImageProcessor.createWorkingFile(context, "captured", "jpg")
                ImageProcessor.normalizeCapturedPhoto(rawFile, dest).also {
                    rawFile.delete()
                }
            }.onSuccess { info ->
                _uiState.value = PhotoSessionUiState(
                    originalPhoto = info,
                    workingPhoto = info,
                    hasCropped = false,
                    isBusy = false,
                )
                onReady()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Failed to prepare captured photo",
                    )
                }
            }
        }
    }

    fun importGalleryPhoto(context: Context, uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val dest = ImageProcessor.createWorkingFile(context, "imported", "jpg")
                ImageProcessor.importFromUri(context, uri, dest)
            }.onSuccess { info ->
                _uiState.value = PhotoSessionUiState(
                    originalPhoto = info,
                    workingPhoto = info,
                    hasCropped = false,
                    isBusy = false,
                )
                onReady()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Failed to open selected photo",
                    )
                }
            }
        }
    }

    fun applyCrop(
        context: Context,
        cropRect: NormalizedCropRect,
        rotationQuarterTurns: Int,
        flipHorizontal: Boolean,
        onDone: () -> Unit,
    ) {
        val current = _uiState.value.workingPhoto ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                val dest = ImageProcessor.createWorkingFile(context, "cropped", "jpg")
                ImageProcessor.cropAndTransformImage(
                    sourceFile = current.file,
                    cropRect = cropRect,
                    rotationQuarterTurns = rotationQuarterTurns,
                    flipHorizontal = flipHorizontal,
                    destFile = dest,
                )
            }.onSuccess { croppedInfo ->
                _uiState.update {
                    it.copy(
                        workingPhoto = croppedInfo,
                        hasCropped = true,
                        lastCompressionResult = null,
                        lastSavedMedia = null,
                        isBusy = false,
                        statusMessage = "Crop applied (${croppedInfo.width} × ${croppedInfo.height})",
                    )
                }
                onDone()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Failed to crop image",
                    )
                }
            }
        }
    }

    fun resetToOriginal() {
        val original = _uiState.value.originalPhoto ?: return
        _uiState.update {
            it.copy(
                workingPhoto = original,
                hasCropped = false,
                lastCompressionResult = null,
                lastSavedMedia = null,
                statusMessage = "Restored original photo",
            )
        }
    }

    fun saveWorkingPhotoToGallery(context: Context) {
        val working = _uiState.value.workingPhoto ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                val name = GallerySaver.generateTimestampName(
                    prefix = if (_uiState.value.hasCropped) "airCAM_Crop" else "airCAM_HQ",
                    extension = "jpg",
                )
                GallerySaver.saveImageToGallery(context, working.file, name, working.mimeType)
            }.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        lastSavedMedia = saved,
                        statusMessage = "Saved to ${saved.locationLabel}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Could not save photo",
                    )
                }
            }
        }
    }

    fun saveCompressedResult(context: Context, result: CompressionResult) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                val name = GallerySaver.generateTimestampName("airCAM_11zon", result.format.extension)
                GallerySaver.saveImageToGallery(
                    context = context,
                    sourceFile = result.outputFile,
                    displayName = name,
                    mimeType = result.format.mimeType,
                )
            }.onSuccess { saved ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        lastCompressionResult = result,
                        lastSavedMedia = saved,
                        statusMessage = "Saved compressed photo to ${saved.locationLabel}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Could not save compressed photo",
                    )
                }
            }
        }
    }

    fun recordWebSavedMedia(saved: SavedMediaResult) {
        _uiState.update {
            it.copy(
                lastSavedMedia = saved,
                statusMessage = "11zon saved ${saved.locationLabel}",
                errorMessage = null,
            )
        }
    }

    suspend fun runCompression(context: Context, config: CompressionConfig): Result<CompressionResult> {
        val working = _uiState.value.workingPhoto
            ?: return Result.failure(IllegalStateException("No photo available"))
        return runCatching {
            val dest = ImageProcessor.createWorkingFile(context, "compressed", config.format.extension)
            ImageProcessor.compressImage(working.file, config, dest)
        }.onSuccess { res ->
            _uiState.update { it.copy(lastCompressionResult = res) }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
