package com.zoncam.camera.ui.crop

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zoncam.camera.image.CropAspectRatio
import com.zoncam.camera.image.CropHandle
import com.zoncam.camera.image.ImageInfo
import com.zoncam.camera.image.ImageProcessor
import com.zoncam.camera.image.NormalizedCropRect
import com.zoncam.camera.image.fitCropRectToAspect
import com.zoncam.camera.image.updateCropRectByHandle
import com.zoncam.camera.ui.theme.AirRedBright
import com.zoncam.camera.ui.theme.AirTextPrimary
import com.zoncam.camera.ui.theme.AirTextSecondary
import com.zoncam.camera.ui.theme.AmbientGlassBackdrop
import com.zoncam.camera.ui.theme.GlassIconCircle
import com.zoncam.camera.ui.theme.chipLiquidGlass
import com.zoncam.camera.ui.theme.liquidGlass
import com.zoncam.camera.ui.theme.redLiquidGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CropScreen(
    photo: ImageInfo,
    isApplying: Boolean,
    onBack: () -> Unit,
    onApplyCrop: (cropRect: NormalizedCropRect, rotationQuarterTurns: Int, flipHorizontal: Boolean) -> Unit,
) {
    var baseBitmap by remember(photo.file.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var displayBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var rotationTurns by remember { mutableIntStateOf(0) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var aspectChoice by remember { mutableStateOf(CropAspectRatio.FREE) }
    var cropRect by remember { mutableStateOf(NormalizedCropRect.Full) }

    LaunchedEffect(photo.file.absolutePath) {
        baseBitmap = ImageProcessor.loadPreviewBitmap(photo.file, maxDimension = 1800)
    }

    LaunchedEffect(baseBitmap, rotationTurns, flipHorizontal) {
        val src = baseBitmap
        if (src == null) {
            displayBitmap = null
            return@LaunchedEffect
        }
        val transformed = withContext(Dispatchers.Default) {
            if ((rotationTurns % 4) == 0 && !flipHorizontal) {
                src
            } else {
                val matrix = Matrix().apply {
                    if (flipHorizontal) postScale(-1f, 1f)
                    val deg = ((rotationTurns % 4) + 4) % 4 * 90f
                    if (deg != 0f) postRotate(deg)
                }
                Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            }
        }
        val prev = displayBitmap
        displayBitmap = transformed
        if (prev != null && prev !== src && prev !== transformed) {
            prev.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val d = displayBitmap
            val b = baseBitmap
            if (d != null && d !== b) d.recycle()
            b?.recycle()
        }
    }

    val fullW = if (rotationTurns % 2 == 0) photo.width else photo.height
    val fullH = if (rotationTurns % 2 == 0) photo.height else photo.width
    val targetOutW = cropRect.pixelWidth(fullW)
    val targetOutH = cropRect.pixelHeight(fullH)

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Glass Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassIconCircle(onClick = onBack, enabled = !isApplying) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Cancel",
                        tint = AirTextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .liquidGlass(RoundedCornerShape(22.dp), elevation = 8.dp)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Crop · $targetOutW × $targetOutH px",
                        color = AirRedBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                GlassIconCircle(
                    enabled = !isApplying,
                    onClick = {
                        rotationTurns = 0
                        flipHorizontal = false
                        aspectChoice = CropAspectRatio.FREE
                        cropRect = NormalizedCropRect.Full
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset crop",
                        tint = AirTextSecondary,
                    )
                }
            }

            // Interactive crop canvas
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = displayBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = AirRedBright)
                } else {
                    val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val scale = min(canvasW / bmp.width.toFloat(), canvasH / bmp.height.toFloat())
                    val dispW = bmp.width * scale
                    val dispH = bmp.height * scale
                    val imgLeft = (canvasW - dispW) * 0.5f
                    val imgTop = (canvasH - dispH) * 0.5f
                    val imgRect = Rect(imgLeft, imgTop, imgLeft + dispW, imgTop + dispH)

                    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                    val handleHitPx = with(LocalDensity.current) { 28.dp.toPx() }
                    val currentCropState = rememberUpdatedState(cropRect)
                    val currentAspectState = rememberUpdatedState(aspectChoice.ratio)
                    val currentFullW = rememberUpdatedState(fullW)
                    val currentFullH = rememberUpdatedState(fullH)

                    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(imgRect, bmp.width, bmp.height) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val c = currentCropState.value
                                        val rectPx = Rect(
                                            left = imgRect.left + c.left * imgRect.width,
                                            top = imgRect.top + c.top * imgRect.height,
                                            right = imgRect.left + c.right * imgRect.width,
                                            bottom = imgRect.top + c.bottom * imgRect.height,
                                        )
                                        activeHandle = hitTestCropHandle(startOffset, rectPx, handleHitPx)
                                    },
                                    onDragEnd = { activeHandle = null },
                                    onDragCancel = { activeHandle = null },
                                    onDrag = { change, dragAmount ->
                                        val handle = activeHandle ?: return@detectDragGestures
                                        change.consume()
                                        val dx = dragAmount.x / imgRect.width.coerceAtLeast(1f)
                                        val dy = dragAmount.y / imgRect.height.coerceAtLeast(1f)
                                        cropRect = updateCropRectByHandle(
                                            rect = currentCropState.value,
                                            handle = handle,
                                            dx = dx,
                                            dy = dy,
                                            targetAspect = currentAspectState.value,
                                            imageWidth = currentFullW.value,
                                            imageHeight = currentFullH.value,
                                        )
                                    },
                                )
                            },
                    ) {
                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(imgRect.left.roundToInt(), imgRect.top.roundToInt()),
                            dstSize = IntSize(imgRect.width.roundToInt(), imgRect.height.roundToInt()),
                        )

                        val cropPx = Rect(
                            left = imgRect.left + cropRect.left * imgRect.width,
                            top = imgRect.top + cropRect.top * imgRect.height,
                            right = imgRect.left + cropRect.right * imgRect.width,
                            bottom = imgRect.top + cropRect.bottom * imgRect.height,
                        )

                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(imgRect)
                            addRect(cropPx)
                        }
                        drawPath(path = maskPath, color = Color.Black.copy(alpha = 0.65f))

                        val thirdColor = Color.White.copy(alpha = 0.30f)
                        val thin = 1.dp.toPx()
                        drawLine(
                            thirdColor,
                            Offset(cropPx.left + cropPx.width / 3f, cropPx.top),
                            Offset(cropPx.left + cropPx.width / 3f, cropPx.bottom),
                            thin,
                        )
                        drawLine(
                            thirdColor,
                            Offset(cropPx.left + cropPx.width * 2f / 3f, cropPx.top),
                            Offset(cropPx.left + cropPx.width * 2f / 3f, cropPx.bottom),
                            thin,
                        )
                        drawLine(
                            thirdColor,
                            Offset(cropPx.left, cropPx.top + cropPx.height / 3f),
                            Offset(cropPx.right, cropPx.top + cropPx.height / 3f),
                            thin,
                        )
                        drawLine(
                            thirdColor,
                            Offset(cropPx.left, cropPx.top + cropPx.height * 2f / 3f),
                            Offset(cropPx.right, cropPx.top + cropPx.height * 2f / 3f),
                            thin,
                        )

                        drawRect(
                            color = Color.White,
                            topLeft = Offset(cropPx.left, cropPx.top),
                            size = Size(cropPx.width, cropPx.height),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )

                        val arm = min(24.dp.toPx(), min(cropPx.width, cropPx.height) * 0.35f)
                        val cornerStroke = 3.5.dp.toPx()
                        val cornerColor = AirRedBright
                        drawLine(cornerColor, Offset(cropPx.left, cropPx.top), Offset(cropPx.left + arm, cropPx.top), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.left, cropPx.top), Offset(cropPx.left, cropPx.top + arm), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.right, cropPx.top), Offset(cropPx.right - arm, cropPx.top), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.right, cropPx.top), Offset(cropPx.right, cropPx.top + arm), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.left, cropPx.bottom), Offset(cropPx.left + arm, cropPx.bottom), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.left, cropPx.bottom), Offset(cropPx.left, cropPx.bottom - arm), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.right, cropPx.bottom), Offset(cropPx.right - arm, cropPx.bottom), cornerStroke)
                        drawLine(cornerColor, Offset(cropPx.right, cropPx.bottom), Offset(cropPx.right, cropPx.bottom - arm), cornerStroke)

                        val edgeArm = min(18.dp.toPx(), min(cropPx.width, cropPx.height) * 0.25f)
                        val midX = (cropPx.left + cropPx.right) * 0.5f
                        val midY = (cropPx.top + cropPx.bottom) * 0.5f
                        drawLine(Color.White, Offset(midX - edgeArm * 0.5f, cropPx.top), Offset(midX + edgeArm * 0.5f, cropPx.top), cornerStroke)
                        drawLine(Color.White, Offset(midX - edgeArm * 0.5f, cropPx.bottom), Offset(midX + edgeArm * 0.5f, cropPx.bottom), cornerStroke)
                        drawLine(Color.White, Offset(cropPx.left, midY - edgeArm * 0.5f), Offset(cropPx.left, midY + edgeArm * 0.5f), cornerStroke)
                        drawLine(Color.White, Offset(cropPx.right, midY - edgeArm * 0.5f), Offset(cropPx.right, midY + edgeArm * 0.5f), cornerStroke)
                    }
                }
            }

            // Floating Frosted Glass Crop Controls Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    .liquidGlass(shape = RoundedCornerShape(36.dp), elevation = 16.dp)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CropAspectRatio.entries.forEach { preset ->
                        val selected = aspectChoice == preset
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .then(
                                    if (selected) {
                                        Modifier.redLiquidGlass(RoundedCornerShape(20.dp), elevation = 4.dp)
                                    } else {
                                        Modifier.chipLiquidGlass(RoundedCornerShape(20.dp))
                                    }
                                )
                                .clickable {
                                    aspectChoice = preset
                                    cropRect = fitCropRectToAspect(
                                        current = cropRect,
                                        targetAspect = preset.ratio,
                                        imageWidth = fullW,
                                        imageHeight = fullH,
                                    )
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = preset.label,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                val applyEnabled = !isApplying && displayBitmap != null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .height(52.dp)
                            .chipLiquidGlass(RoundedCornerShape(26.dp))
                            .clickable(enabled = !isApplying) {
                                rotationTurns = (rotationTurns + 1) % 4
                                val nextW = if (rotationTurns % 2 == 0) photo.width else photo.height
                                val nextH = if (rotationTurns % 2 == 0) photo.height else photo.width
                                cropRect = fitCropRectToAspect(
                                    current = NormalizedCropRect.Full,
                                    targetAspect = aspectChoice.ratio,
                                    imageWidth = nextW,
                                    imageHeight = nextH,
                                )
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.RotateRight,
                            contentDescription = "Rotate 90 degrees",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }

                    Row(
                        modifier = Modifier
                            .height(52.dp)
                            .then(
                                if (flipHorizontal) {
                                    Modifier.redLiquidGlass(RoundedCornerShape(26.dp), elevation = 4.dp)
                                } else {
                                    Modifier.chipLiquidGlass(RoundedCornerShape(26.dp))
                                }
                            )
                            .clickable(enabled = !isApplying) { flipHorizontal = !flipHorizontal }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Flip,
                            contentDescription = "Flip horizontal",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Flip", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .alpha(if (applyEnabled) 1f else 0.55f)
                            .redLiquidGlass(RoundedCornerShape(26.dp), elevation = 10.dp)
                            .clickable(enabled = applyEnabled) {
                                onApplyCrop(cropRect, rotationTurns, flipHorizontal)
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Apply crop",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun hitTestCropHandle(touch: Offset, rect: Rect, hitRadiusPx: Float): CropHandle? {
    val corners = listOf(
        CropHandle.TOP_LEFT to Offset(rect.left, rect.top),
        CropHandle.TOP_RIGHT to Offset(rect.right, rect.top),
        CropHandle.BOTTOM_LEFT to Offset(rect.left, rect.bottom),
        CropHandle.BOTTOM_RIGHT to Offset(rect.right, rect.bottom),
    )
    corners.minByOrNull { (_, p) -> hypot(touch.x - p.x, touch.y - p.y) }?.let { (handle, pt) ->
        if (hypot(touch.x - pt.x, touch.y - pt.y) <= hitRadiusPx * 1.15f) {
            return handle
        }
    }

    val nearVertSpan = touch.y in (rect.top - hitRadiusPx)..(rect.bottom + hitRadiusPx)
    val nearHorizSpan = touch.x in (rect.left - hitRadiusPx)..(rect.right + hitRadiusPx)
    if (nearVertSpan && abs(touch.x - rect.left) <= hitRadiusPx) return CropHandle.LEFT
    if (nearVertSpan && abs(touch.x - rect.right) <= hitRadiusPx) return CropHandle.RIGHT
    if (nearHorizSpan && abs(touch.y - rect.top) <= hitRadiusPx) return CropHandle.TOP
    if (nearHorizSpan && abs(touch.y - rect.bottom) <= hitRadiusPx) return CropHandle.BOTTOM

    if (rect.contains(touch)) return CropHandle.MOVE
    return null
}
