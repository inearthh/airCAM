package com.zoncam.camera.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoncam.camera.PhotoSessionUiState
import com.zoncam.camera.image.GallerySaver
import com.zoncam.camera.image.ImageProcessor
import com.zoncam.camera.image.formatFileSize
import com.zoncam.camera.ui.theme.AirGlassChipBorder
import com.zoncam.camera.ui.theme.AirGlassSlotFill
import com.zoncam.camera.ui.theme.AirRedBright
import com.zoncam.camera.ui.theme.AirSurfaceElevated
import com.zoncam.camera.ui.theme.AirTextMuted
import com.zoncam.camera.ui.theme.AirTextPrimary
import com.zoncam.camera.ui.theme.AirTextSoft
import com.zoncam.camera.ui.theme.AmbientGlassBackdrop
import com.zoncam.camera.ui.theme.GlassIconCircle
import com.zoncam.camera.ui.theme.chipLiquidGlass
import com.zoncam.camera.ui.theme.liquidGlass
import com.zoncam.camera.ui.theme.redLiquidGlass

@Composable
fun PostCaptureScreen(
    uiState: PhotoSessionUiState,
    onRetake: () -> Unit,
    onOpenCrop: () -> Unit,
    onOpenZonWeb: () -> Unit,
    onOpenOfflineCompress: () -> Unit,
    onSaveOriginal: () -> Unit,
    onResetToOriginal: () -> Unit,
    onDismissStatus: () -> Unit,
) {
    val context = LocalContext.current
    val working = uiState.workingPhoto

    var previewBitmap by remember(working?.file?.absolutePath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(working?.file?.absolutePath) {
        val file = working?.file
        previewBitmap = if (file != null) {
            ImageProcessor.loadPreviewBitmap(file, maxDimension = 1800)
        } else {
            null
        }
    }

    DisposableEffect(working?.file?.absolutePath) {
        onDispose {
            previewBitmap?.recycle()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Glass Action Bar (PhotoReady.dc.html)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .liquidGlass(RoundedCornerShape(22.dp), elevation = 8.dp)
                        .clickable(onClick = onRetake)
                        .padding(start = 10.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Retake photo",
                        tint = AirTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Retake",
                        color = AirTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (working != null) {
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .liquidGlass(RoundedCornerShape(22.dp), elevation = 8.dp)
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${working.width}×${working.height} · ${formatFileSize(working.sizeBytes)}",
                            color = if (uiState.hasCropped) AirRedBright else AirTextSoft,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                if (uiState.hasCropped) {
                    GlassIconCircle(
                        onClick = onResetToOriginal,
                        enabled = !uiState.isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = "Restore original photo",
                            tint = AirRedBright,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                if (working != null) {
                    GlassIconCircle(
                        onClick = { GallerySaver.shareImage(context, working.file, working.mimeType) },
                        enabled = !uiState.isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = "Share",
                            tint = AirTextPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    GlassIconCircle(
                        onClick = onSaveOriginal,
                        enabled = !uiState.isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Save to gallery",
                            tint = AirRedBright,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // Glass Photo Preview Slot
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(AirGlassSlotFill)
                    .border(1.dp, AirGlassChipBorder, RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    CircularProgressIndicator(color = AirRedBright)
                }

                val status = uiState.statusMessage
                if (status != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(12.dp)
                            .clickable { onDismissStatus() },
                        shape = RoundedCornerShape(999.dp),
                        color = AirSurfaceElevated.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, AirRedBright.copy(alpha = 0.65f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = AirRedBright,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = status,
                                color = AirTextPrimary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Floating Frosted Glass Bottom Sheet (PhotoReady.dc.html)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    .liquidGlass(shape = RoundedCornerShape(36.dp), elevation = 16.dp)
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.35f)),
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = if (uiState.hasCropped) "Cropped photo ready" else "Photo ready",
                    color = AirTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Crop it, or compress it to share.",
                    color = AirTextMuted,
                    fontSize = 14.sp,
                )

                Spacer(Modifier.height(12.dp))

                val buttonsEnabled = working != null && !uiState.isBusy
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .alpha(if (buttonsEnabled) 1f else 0.55f)
                            .chipLiquidGlass(RoundedCornerShape(26.dp))
                            .clickable(enabled = buttonsEnabled, onClick = onOpenCrop),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Crop,
                            contentDescription = null,
                            tint = AirTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.hasCropped) "Crop again" else "Crop",
                            color = AirTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .alpha(if (buttonsEnabled) 1f else 0.55f)
                            .chipLiquidGlass(RoundedCornerShape(26.dp))
                            .clickable(enabled = buttonsEnabled, onClick = onOpenOfflineCompress),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compress,
                            contentDescription = null,
                            tint = AirTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Quick compress",
                            color = AirTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .alpha(if (buttonsEnabled) 1f else 0.55f)
                        .redLiquidGlass(RoundedCornerShape(34.dp), elevation = 12.dp)
                        .clickable(enabled = buttonsEnabled, onClick = onOpenZonWeb)
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Open in 11zon Image Compressor",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "imagecompressor.11zon.com · auto-loads photo",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
