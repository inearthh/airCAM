package com.zoncam.camera.ui.compress

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoncam.camera.image.CompressMode
import com.zoncam.camera.image.CompressionConfig
import com.zoncam.camera.image.CompressionResult
import com.zoncam.camera.image.GallerySaver
import com.zoncam.camera.image.ImageInfo
import com.zoncam.camera.image.ImageProcessor
import com.zoncam.camera.image.OutputFormat
import com.zoncam.camera.image.computeReductionPercent
import com.zoncam.camera.image.formatFileSize
import com.zoncam.camera.image.sliderLevelToQuality
import com.zoncam.camera.ui.theme.AirBlack
import com.zoncam.camera.ui.theme.AirGlassBorder
import com.zoncam.camera.ui.theme.AirGlassChipBorder
import com.zoncam.camera.ui.theme.AirGlassSlotFill
import com.zoncam.camera.ui.theme.AirRedBright
import com.zoncam.camera.ui.theme.AirRedContainer
import com.zoncam.camera.ui.theme.AirSurfaceElevated
import com.zoncam.camera.ui.theme.AirTextPrimary
import com.zoncam.camera.ui.theme.AirTextSecondary
import com.zoncam.camera.ui.theme.AirTextSoft
import com.zoncam.camera.ui.theme.AmbientGlassBackdrop
import com.zoncam.camera.ui.theme.GlassIconCircle
import com.zoncam.camera.ui.theme.chipLiquidGlass
import com.zoncam.camera.ui.theme.liquidGlass
import com.zoncam.camera.ui.theme.redLiquidGlass
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class ResizeOption(val label: String, val maxPx: Int?)

private val RESIZE_OPTIONS = listOf(
    ResizeOption("Original", null),
    ResizeOption("2048px", 2048),
    ResizeOption("1280px", 1280),
    ResizeOption("800px", 800),
)

private val TARGET_KB_PRESETS = listOf(20, 50, 100, 200, 500, 1024)
private val SLIDER_PRESETS = listOf(25, 50, 60, 75, 90)

@Composable
fun NativeCompressScreen(
    photo: ImageInfo,
    isSaving: Boolean,
    statusMessage: String?,
    onBack: () -> Unit,
    onOpenCrop: () -> Unit,
    onOpenZonWeb: () -> Unit,
    onRunCompression: suspend (CompressionConfig) -> Result<CompressionResult>,
    onSaveCompressed: (CompressionResult) -> Unit,
) {
    val context = LocalContext.current

    var mode by remember { mutableStateOf(CompressMode.SLIDER) }
    var compressionLevel by remember { mutableIntStateOf(60) }
    var targetKbText by remember { mutableStateOf("100") }
    var targetKb by remember { mutableIntStateOf(100) }
    var outputFormat by remember { mutableStateOf(OutputFormat.JPEG) }
    var maxDimensionPx by remember { mutableStateOf<Int?>(null) }

    var isCompressing by remember { mutableStateOf(false) }
    var compressionError by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<CompressionResult?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val activeConfig = remember(mode, compressionLevel, targetKb, outputFormat, maxDimensionPx) {
        CompressionConfig(
            mode = mode,
            compressionLevelPercent = compressionLevel,
            targetSizeKb = targetKb,
            format = outputFormat,
            maxDimensionPx = maxDimensionPx,
        )
    }

    LaunchedEffect(photo.file.absolutePath, activeConfig) {
        delay(150)
        isCompressing = true
        compressionError = null
        onRunCompression(activeConfig)
            .onSuccess { res ->
                result = res
                val bmp = ImageProcessor.loadPreviewBitmap(res.outputFile, maxDimension = 1400)
                val old = previewBitmap
                previewBitmap = bmp
                old?.recycle()
            }
            .onFailure { err ->
                compressionError = err.message ?: "Compression failed"
            }
        isCompressing = false
    }

    DisposableEffect(Unit) {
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
            // Top Glass Header Bar (Compressor.dc.html)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassIconCircle(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = AirTextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                ) {
                    Text(
                        text = "Quick Compressor",
                        color = AirTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Offline mode",
                        color = AirTextSecondary,
                        fontSize = 12.sp,
                    )
                }

                GlassIconCircle(onClick = onOpenCrop) {
                    Icon(
                        imageVector = Icons.Rounded.Crop,
                        contentDescription = "Crop",
                        tint = AirTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                GlassIconCircle(onClick = onOpenZonWeb) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = "Open web compressor",
                        tint = AirTextPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            // Scrollable Glass Cards
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Glass Photo Preview Slot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(AirGlassSlotFill)
                        .border(1.dp, AirGlassChipBorder, RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Compressed preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (isCompressing) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AirBlack.copy(alpha = 0.78f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = AirRedBright,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Compressing...", color = AirTextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Original vs After Glass Stats Card
                val res = result
                val savedPct = if (res != null) {
                    computeReductionPercent(photo.sizeBytes, res.sizeBytes)
                } else {
                    0
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(24.dp), elevation = 10.dp)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Original", color = AirTextSecondary, fontSize = 12.sp)
                        Text(
                            text = formatFileSize(photo.sizeBytes),
                            color = AirTextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${photo.width}×${photo.height}",
                            color = AirTextSecondary,
                            fontSize = 12.sp,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(AirRedContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (res == null) "..." else if (savedPct >= 0) "−$savedPct%" else "+${-savedPct}%",
                            color = AirRedBright,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("After", color = AirTextSecondary, fontSize = 12.sp)
                        Text(
                            text = res?.let { formatFileSize(it.sizeBytes) } ?: "...",
                            color = AirRedBright,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = res?.let { "${it.width}×${it.height} · Q${it.qualityUsed}" } ?: "",
                            color = AirTextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }

                if (result?.wasDownscaledToFitTarget == true && mode == CompressMode.TARGET_KB) {
                    Text(
                        text = "Dimensions were gently scaled to hit your ${targetKb} KB target.",
                        color = AirRedBright,
                        fontSize = 11.sp,
                    )
                }

                if (compressionError != null) {
                    Text(
                        text = compressionError.orEmpty(),
                        color = AirRedBright,
                        fontSize = 12.sp,
                    )
                }

                // Glass Segmented Mode Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(24.dp), elevation = 8.dp)
                        .padding(4.dp),
                ) {
                    CompressMode.entries.forEach { tab ->
                        val selected = mode == tab
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .then(
                                    if (selected) {
                                        Modifier.redLiquidGlass(RoundedCornerShape(20.dp), elevation = 6.dp)
                                    } else {
                                        Modifier.clip(RoundedCornerShape(20.dp))
                                    }
                                )
                                .clickable { mode = tab },
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) Color.White else AirTextSoft,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Compression Level / Target Size Glass Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(24.dp), elevation = 10.dp)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    if (mode == CompressMode.SLIDER) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column {
                                Text(
                                    text = "Compression level",
                                    color = AirTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (outputFormat == OutputFormat.PNG) {
                                        "PNG lossless · resize below if needed"
                                    } else {
                                        "Higher % compresses more · ${outputFormat.label} Q${sliderLevelToQuality(compressionLevel)}"
                                    },
                                    color = AirTextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            Text(
                                text = "$compressionLevel%",
                                color = AirRedBright,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Slider(
                            value = compressionLevel.toFloat(),
                            onValueChange = { compressionLevel = it.roundToInt().coerceIn(1, 100) },
                            valueRange = 1f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = AirRedBright,
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                            ),
                        )

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SLIDER_PRESETS.forEach { preset ->
                                val active = compressionLevel == preset
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .then(
                                            if (active) {
                                                Modifier.redLiquidGlass(RoundedCornerShape(20.dp), elevation = 6.dp)
                                            } else {
                                                Modifier.chipLiquidGlass(RoundedCornerShape(20.dp))
                                            }
                                        )
                                        .clickable { compressionLevel = preset },
                                ) {
                                    Text(
                                        text = "$preset%",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Target file size (KB)",
                            color = AirTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TARGET_KB_PRESETS.forEach { presetKb ->
                                val active = targetKb == presetKb
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(40.dp)
                                        .then(
                                            if (active) {
                                                Modifier.redLiquidGlass(RoundedCornerShape(20.dp), elevation = 6.dp)
                                            } else {
                                                Modifier.chipLiquidGlass(RoundedCornerShape(20.dp))
                                            }
                                        )
                                        .clickable {
                                            targetKb = presetKb
                                            targetKbText = presetKb.toString()
                                        }
                                        .padding(horizontal = 16.dp),
                                ) {
                                    Text(
                                        text = if (presetKb >= 1024) "1 MB" else "$presetKb KB",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = targetKbText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(5)
                                targetKbText = digits
                                digits.toIntOrNull()?.takeIf { it >= 5 }?.let {
                                    targetKb = it
                                }
                            },
                            label = { Text("Custom KB (min 5)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AirRedBright,
                                unfocusedBorderColor = AirGlassBorder,
                                focusedLabelColor = AirRedBright,
                                unfocusedLabelColor = AirTextSecondary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Format & Max Resolution Section
                Text(
                    text = "Format & max resolution",
                    color = AirTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutputFormat.entries.forEach { fmt ->
                        val active = outputFormat == fmt
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(40.dp)
                                .then(
                                    if (active) {
                                        Modifier.redLiquidGlass(RoundedCornerShape(20.dp), elevation = 6.dp)
                                    } else {
                                        Modifier.chipLiquidGlass(RoundedCornerShape(20.dp))
                                    }
                                )
                                .clickable { outputFormat = fmt }
                                .padding(horizontal = 20.dp),
                        ) {
                            Text(
                                text = fmt.label,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RESIZE_OPTIONS.forEach { opt ->
                        val active = maxDimensionPx == opt.maxPx
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .then(
                                    if (active) {
                                        Modifier.redLiquidGlass(RoundedCornerShape(18.dp), elevation = 4.dp)
                                    } else {
                                        Modifier.chipLiquidGlass(RoundedCornerShape(18.dp))
                                    }
                                )
                                .clickable { maxDimensionPx = opt.maxPx },
                        ) {
                            Text(
                                text = opt.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (statusMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AirSurfaceElevated.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, AirRedBright.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = AirRedBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = statusMessage,
                                color = AirTextPrimary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
            }

            // Floating Frosted Glass Bottom Bar (Compressor.dc.html)
            val actionEnabled = result != null && !isCompressing && !isSaving
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .liquidGlass(RoundedCornerShape(40.dp), elevation = 16.dp)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .width(120.dp)
                        .height(56.dp)
                        .alpha(if (actionEnabled) 1f else 0.55f)
                        .chipLiquidGlass(RoundedCornerShape(28.dp))
                        .clickable(enabled = actionEnabled) {
                            val r = result ?: return@clickable
                            GallerySaver.shareImage(context, r.outputFile, r.format.mimeType)
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.IosShare,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Share",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .alpha(if (actionEnabled) 1f else 0.55f)
                        .redLiquidGlass(RoundedCornerShape(28.dp), elevation = 10.dp)
                        .clickable(enabled = actionEnabled) {
                            val r = result ?: return@clickable
                            onSaveCompressed(r)
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = result?.let { "Save (${formatFileSize(it.sizeBytes)})" } ?: "Save Compressed",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
