package com.zoncam.camera.ui.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zoncam.camera.image.ImageProcessor
import com.zoncam.camera.ui.theme.AirCameraDark
import com.zoncam.camera.ui.theme.AirGlassBorder
import com.zoncam.camera.ui.theme.AirRed
import com.zoncam.camera.ui.theme.AirRedBright
import com.zoncam.camera.ui.theme.AirRedContainer
import com.zoncam.camera.ui.theme.AirSurfaceElevated
import com.zoncam.camera.ui.theme.AirTextPrimary
import com.zoncam.camera.ui.theme.AirTextSecondary
import com.zoncam.camera.ui.theme.AmbientGlassBackdrop
import com.zoncam.camera.ui.theme.GlassIconCircle
import com.zoncam.camera.ui.theme.chipLiquidGlass
import com.zoncam.camera.ui.theme.liquidGlass
import com.zoncam.camera.ui.theme.redLiquidGlass
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CameraAspectChoice(val label: String, val cameraXRatio: Int) {
    FOUR_THREE("4:3 HQ", AspectRatio.RATIO_4_3),
    SIXTEEN_NINE("16:9", AspectRatio.RATIO_16_9),
}

enum class ShutterTimer(val seconds: Int, val badge: String?) {
    OFF(0, null),
    THREE(3, "3s"),
    TEN(10, "10s"),
}

@Composable
fun CameraScreen(
    isProcessing: Boolean,
    errorMessage: String?,
    onPhotoCaptured: (File) -> Unit,
    onGalleryPhotoPicked: (Uri) -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onGalleryPhotoPicked(uri)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var useFrontCamera by remember { mutableStateOf(false) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var shutterTimer by remember { mutableStateOf(ShutterTimer.OFF) }
    var aspectChoice by remember { mutableStateOf(CameraAspectChoice.FOUR_THREE) }
    var showGrid by remember { mutableStateOf(true) }
    var showTunePanel by remember { mutableStateOf(false) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(4f) }
    var exposureIndex by remember { mutableIntStateOf(0) }
    var exposureRange by remember { mutableStateOf(0..0) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var captureFlashVisible by remember { mutableStateOf(false) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var cameraBindError by remember { mutableStateOf<String?>(null) }

    val focusAnim = remember { Animatable(0f) }
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            focusAnim.snapTo(1.25f)
            focusAnim.animateTo(1f, animationSpec = tween(220))
            delay(1050)
            focusPoint = null
        }
    }

    LaunchedEffect(captureFlashVisible) {
        if (captureFlashVisible) {
            delay(130)
            captureFlashVisible = false
        }
    }

    fun captureNow() {
        val capture = imageCapture ?: return
        isTakingPhoto = true
        captureFlashVisible = true
        val rawFile = ImageProcessor.createWorkingFile(context, "raw_cam", "jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isTakingPhoto = false
                    onPhotoCaptured(rawFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    isTakingPhoto = false
                    rawFile.delete()
                    cameraBindError = exception.message ?: "Capture failed"
                }
            },
        )
    }

    fun handleShutterClick() {
        if (countdownRemaining > 0) {
            countdownJob?.cancel()
            countdownJob = null
            countdownRemaining = 0
            return
        }
        if (shutterTimer == ShutterTimer.OFF) {
            captureNow()
        } else {
            countdownJob?.cancel()
            countdownJob = scope.launch {
                for (sec in shutterTimer.seconds downTo 1) {
                    countdownRemaining = sec
                    delay(1000)
                }
                countdownRemaining = 0
                captureNow()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { countdownJob?.cancel() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackdrop(baseColor = AirCameraDark, cameraMode = true)

        if (!hasCameraPermission) {
            PermissionPlaceholder(
                showSettingsShortcut = permissionRequestedOnce,
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                onPickFromGallery = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
            )
        } else {
            val previewView = remember {
                PreviewView(context).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
            }

            DisposableEffect(
                lifecycleOwner,
                hasCameraPermission,
                useFrontCamera,
                aspectChoice,
            ) {
                var cameraProvider: ProcessCameraProvider? = null
                val providerFuture = ProcessCameraProvider.getInstance(context)
                val mainExecutor = ContextCompat.getMainExecutor(context)

                providerFuture.addListener({
                    runCatching {
                        val provider = providerFuture.get()
                        cameraProvider = provider

                        val requestedSelector = if (useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        val selector = when {
                            provider.hasCamera(requestedSelector) -> requestedSelector
                            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                            provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                            else -> error("No camera hardware detected on this device")
                        }

                        val resolutionSelector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(
                                AspectRatioStrategy(
                                    aspectChoice.cameraXRatio,
                                    AspectRatioStrategy.FALLBACK_RULE_AUTO,
                                )
                            )
                            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                            .build()

                        val preview = Preview.Builder()
                            .setResolutionSelector(resolutionSelector)
                            .build()
                            .also { it.surfaceProvider = previewView.surfaceProvider }

                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setResolutionSelector(resolutionSelector)
                            .setJpegQuality(100)
                            .setFlashMode(flashMode)
                            .build()

                        provider.unbindAll()
                        val boundCamera = provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            capture,
                        )

                        camera = boundCamera
                        imageCapture = capture
                        cameraBindError = null

                        val zoomState = boundCamera.cameraInfo.zoomState.value
                        zoomRatio = zoomState?.zoomRatio ?: 1f
                        maxZoomRatio = (zoomState?.maxZoomRatio ?: 4f).coerceAtLeast(1f)

                        val expState = boundCamera.cameraInfo.exposureState
                        if (expState.isExposureCompensationSupported) {
                            val r = expState.exposureCompensationRange
                            exposureRange = r.lower..r.upper
                            exposureIndex = expState.exposureCompensationIndex
                        } else {
                            exposureRange = 0..0
                            exposureIndex = 0
                        }
                    }.onFailure { err ->
                        cameraBindError = err.message ?: "Unable to start camera preview"
                    }
                }, mainExecutor)

                onDispose {
                    runCatching { cameraProvider?.unbindAll() }
                }
            }

            LaunchedEffect(flashMode, imageCapture) {
                imageCapture?.flashMode = flashMode
            }

            DisposableEffect(previewView, camera) {
                val scaleDetector = ScaleGestureDetector(
                    context,
                    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScale(detector: ScaleGestureDetector): Boolean {
                            val cam = camera ?: return false
                            val currentZoom = cam.cameraInfo.zoomState.value?.zoomRatio ?: zoomRatio
                            val maxZ = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: maxZoomRatio
                            val minZ = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
                            val nextZoom = (currentZoom * detector.scaleFactor).coerceIn(minZ, maxZ)
                            cam.cameraControl.setZoomRatio(nextZoom)
                            zoomRatio = nextZoom
                            return true
                        }
                    },
                )

                previewView.setOnTouchListener { v, event ->
                    scaleDetector.onTouchEvent(event)
                    if (!scaleDetector.isInProgress &&
                        event.action == MotionEvent.ACTION_UP &&
                        event.pointerCount == 1
                    ) {
                        val cam = camera
                        if (cam != null) {
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                            focusPoint = Offset(event.x, event.y)
                        }
                        v.performClick()
                    }
                    true
                }

                onDispose {
                    previewView.setOnTouchListener(null)
                }
            }

            // Full-bleed live camera preview
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
            )

            // Full-screen subtle 3x3 rule-of-thirds grid (matching Main.dc.html)
            if (showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.18f)
                    val w = size.width
                    val h = size.height
                    val stroke = 1.dp.toPx()
                    drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                    drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), stroke)
                    drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                    drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), stroke)
                }
            }

            // Tap-to-focus reticle
            focusPoint?.let { pt ->
                val ringPx = with(LocalDensity.current) { 70.dp.toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pt.x - ringPx / 2f).roundToInt(),
                                (pt.y - ringPx / 2f).roundToInt(),
                            )
                        }
                        .size(70.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = AirRedBright,
                            radius = (size.minDimension / 2f) * focusAnim.value,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }

            // Countdown display
            if (countdownRemaining > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.30f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = countdownRemaining.toString(),
                        color = Color.White,
                        fontSize = 84.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            // Shutter flash feedback
            AnimatedVisibility(
                visible = captureFlashVisible,
                enter = fadeIn(tween(40)),
                exit = fadeOut(tween(120)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.55f)),
                )
            }

            // Floating Top Frosted Glass Bar (Main.dc.html)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .liquidGlass(shape = RoundedCornerShape(28.dp), overCamera = true)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                flashMode = when (flashMode) {
                                    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                    else -> ImageCapture.FLASH_MODE_AUTO
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when (flashMode) {
                                ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                                ImageCapture.FLASH_MODE_OFF -> Icons.Rounded.FlashOff
                                else -> Icons.Rounded.FlashAuto
                            },
                            contentDescription = "Flash",
                            tint = if (flashMode == ImageCapture.FLASH_MODE_ON) AirRedBright else AirTextPrimary,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                shutterTimer = when (shutterTimer) {
                                    ShutterTimer.OFF -> ShutterTimer.THREE
                                    ShutterTimer.THREE -> ShutterTimer.TEN
                                    ShutterTimer.TEN -> ShutterTimer.OFF
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = "Timer",
                                tint = if (shutterTimer != ShutterTimer.OFF) AirRedBright else AirTextPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                            shutterTimer.badge?.let { badge ->
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = badge,
                                    color = AirRedBright,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                aspectChoice = if (aspectChoice == CameraAspectChoice.FOUR_THREE) {
                                    CameraAspectChoice.SIXTEEN_NINE
                                } else {
                                    CameraAspectChoice.FOUR_THREE
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = aspectChoice.label,
                            color = AirTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { showTunePanel = !showTunePanel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Settings",
                            tint = if (showTunePanel || exposureIndex != 0) AirRedBright else AirTextPrimary,
                        )
                    }
                }

                // Expandable Glass Tune Drawer (Grid + EV)
                AnimatedVisibility(
                    visible = showTunePanel,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(24.dp), overCamera = true)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Rule of thirds grid",
                                color = AirTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (showGrid) {
                                            Modifier.redLiquidGlass(RoundedCornerShape(999.dp), elevation = 4.dp)
                                        } else {
                                            Modifier.chipLiquidGlass(RoundedCornerShape(999.dp))
                                        }
                                    )
                                    .clickable { showGrid = !showGrid }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (showGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (showGrid) "On" else "Off",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        if (exposureRange.first < exposureRange.last) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "EV ${if (exposureIndex > 0) "+$exposureIndex" else exposureIndex}",
                                    color = AirRedBright,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(52.dp),
                                )
                                Slider(
                                    value = exposureIndex.toFloat(),
                                    onValueChange = { value ->
                                        val idx = value.roundToInt().coerceIn(exposureRange.first, exposureRange.last)
                                        exposureIndex = idx
                                        camera?.cameraControl?.setExposureCompensationIndex(idx)
                                    },
                                    valueRange = exposureRange.first.toFloat()..exposureRange.last.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = AirRedBright,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // Floating Zoom Pill + Bottom Glass Capture Dock (Main.dc.html)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Floating Zoom Glass Pill
                Row(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(28.dp), overCamera = true)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val zoomSteps = buildList {
                        add(1f)
                        if (maxZoomRatio >= 2f) add(2f)
                        if (maxZoomRatio >= 3f) add(3f)
                    }
                    zoomSteps.forEach { target ->
                        val selected = abs(zoomRatio - target) < 0.25f
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .then(
                                    if (selected) {
                                        Modifier.chipLiquidGlass(CircleShape, overCamera = true)
                                    } else {
                                        Modifier.clip(CircleShape)
                                    }
                                )
                                .clickable {
                                    val clamped = target.coerceAtMost(maxZoomRatio)
                                    camera?.cameraControl?.setZoomRatio(clamped)
                                    zoomRatio = clamped
                                },
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.0fx", target),
                                color = if (selected) AirRedBright else Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                    if (zoomSteps.none { abs(zoomRatio - it) < 0.25f }) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .height(44.dp)
                                .chipLiquidGlass(RoundedCornerShape(22.dp), overCamera = true)
                                .padding(horizontal = 12.dp),
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1fx", zoomRatio),
                                color = AirRedBright,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Floating Frosted Glass Capture Dock
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(40.dp), overCamera = true)
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "HQ PHOTO",
                        color = AirRedBright,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.9.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (countdownRemaining > 0) {
                            "Tap shutter to cancel timer"
                        } else {
                            "Shutter takes an HQ photo, then crop & compress"
                        },
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconCircle(
                            size = 56.dp,
                            enabled = !isTakingPhoto && !isProcessing,
                            overCamera = true,
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = "Gallery",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        // Double-ring Shutter Button (no drop shadow bleeding behind translucent ring)
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(4.dp, Color.White, CircleShape)
                                .padding(9.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        countdownRemaining > 0 -> AirRed
                                        isTakingPhoto || isProcessing -> AirRedBright.copy(alpha = 0.75f)
                                        else -> Color.White
                                    }
                                )
                                .clickable(enabled = !isTakingPhoto && !isProcessing && imageCapture != null) {
                                    handleShutterClick()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isTakingPhoto || isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = AirCameraDark,
                                    strokeWidth = 3.dp,
                                )
                            }
                        }

                        GlassIconCircle(
                            size = 56.dp,
                            enabled = !isTakingPhoto && !isProcessing,
                            overCamera = true,
                            onClick = { useFrontCamera = !useFrontCamera },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = "Switch camera",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }

        val activeError = errorMessage ?: cameraBindError
        if (activeError != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 82.dp, start = 16.dp, end = 16.dp),
                shape = RoundedCornerShape(20.dp),
                color = AirRedContainer,
                border = BorderStroke(1.dp, AirRedBright),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activeError,
                        color = AirTextPrimary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Dismiss",
                        color = AirRedBright,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                cameraBindError = null
                                onDismissError()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionPlaceholder(
    showSettingsShortcut: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .liquidGlass(shape = CircleShape, elevation = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoCamera,
                contentDescription = null,
                tint = AirRedBright,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Camera Access Needed",
            color = AirTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Allow airCAM to capture high-resolution photos, then crop and compress them with 11zon.",
            color = AirTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = if (showSettingsShortcut) onOpenSettings else onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .redLiquidGlass(RoundedCornerShape(999.dp)),
        ) {
            Text(
                text = if (showSettingsShortcut) "Open Camera Permission Settings" else "Enable Camera",
                fontWeight = FontWeight.Bold,
            )
        }
        if (showSettingsShortcut) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AirGlassBorder),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text("Try Permission Prompt Again", color = AirTextPrimary)
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onPickFromGallery,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, AirGlassBorder),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = AirTextPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pick Photo from Gallery Instead", color = AirTextPrimary)
        }
    }
}
