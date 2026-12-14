package com.zoncam.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.zoncam.camera.ui.camera.CameraScreen
import com.zoncam.camera.ui.compress.NativeCompressScreen
import com.zoncam.camera.ui.compress.ZonWebScreen
import com.zoncam.camera.ui.crop.CropScreen
import com.zoncam.camera.ui.studio.PostCaptureScreen

@Composable
fun MainNavigation(
    sessionViewModel: PhotoSessionViewModel = viewModel(),
) {
    val backStack = rememberNavBackStack(CameraRoute)
    val uiState by sessionViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    fun returnToCamera() {
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
        if (backStack.lastOrNull() != CameraRoute) {
            backStack.add(CameraRoute)
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        },
        entryProvider = entryProvider {
            entry<CameraRoute> {
                CameraScreen(
                    isProcessing = uiState.isBusy,
                    errorMessage = uiState.errorMessage,
                    onPhotoCaptured = { rawFile ->
                        sessionViewModel.setCapturedPhoto(context, rawFile) {
                            if (backStack.lastOrNull() == CameraRoute) {
                                backStack.add(StudioRoute)
                            }
                        }
                    },
                    onGalleryPhotoPicked = { uri ->
                        sessionViewModel.importGalleryPhoto(context, uri) {
                            if (backStack.lastOrNull() == CameraRoute) {
                                backStack.add(StudioRoute)
                            }
                        }
                    },
                    onDismissError = sessionViewModel::clearMessages,
                )
            }

            entry<StudioRoute> {
                PostCaptureScreen(
                    uiState = uiState,
                    onRetake = ::returnToCamera,
                    onOpenCrop = { backStack.add(CropRoute) },
                    onOpenZonWeb = { backStack.add(ZonWebRoute) },
                    onOpenOfflineCompress = { backStack.add(CompressRoute) },
                    onSaveOriginal = { sessionViewModel.saveWorkingPhotoToGallery(context) },
                    onResetToOriginal = sessionViewModel::resetToOriginal,
                    onDismissStatus = sessionViewModel::clearMessages,
                )
            }

            entry<CropRoute> {
                val photo = uiState.workingPhoto
                if (photo != null) {
                    CropScreen(
                        photo = photo,
                        isApplying = uiState.isBusy,
                        onBack = { backStack.removeLastOrNull() },
                        onApplyCrop = { cropRect, rotationTurns, flipH ->
                            sessionViewModel.applyCrop(
                                context = context,
                                cropRect = cropRect,
                                rotationQuarterTurns = rotationTurns,
                                flipHorizontal = flipH,
                            ) {
                                backStack.removeLastOrNull()
                            }
                        },
                    )
                }
            }

            entry<CompressRoute> {
                val photo = uiState.workingPhoto
                if (photo != null) {
                    NativeCompressScreen(
                        photo = photo,
                        isSaving = uiState.isBusy,
                        statusMessage = uiState.statusMessage,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenCrop = {
                            backStack.removeLastOrNull()
                            backStack.add(CropRoute)
                        },
                        onOpenZonWeb = {
                            backStack.removeLastOrNull()
                            backStack.add(ZonWebRoute)
                        },
                        onRunCompression = { config ->
                            sessionViewModel.runCompression(context, config)
                        },
                        onSaveCompressed = { res ->
                            sessionViewModel.saveCompressedResult(context, res)
                        },
                    )
                }
            }

            entry<ZonWebRoute> {
                val photo = uiState.workingPhoto
                if (photo != null) {
                    ZonWebScreen(
                        photo = photo,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenOfflineCompress = {
                            backStack.removeLastOrNull()
                            backStack.add(CompressRoute)
                        },
                        onMediaSaved = sessionViewModel::recordWebSavedMedia,
                    )
                }
            }
        },
    )
}
