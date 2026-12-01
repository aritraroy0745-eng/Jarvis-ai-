package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.components.GeminiApiStatusBanner
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.LiveSensorStatusPill
import com.example.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun CameraVisionScreen(
    startWithPicker: Boolean = false,
    visionAnalysis: String?,
    isBusy: Boolean,
    isGeminiConfigured: Boolean = false,
    autoScanTriggerCount: Int = 0,
    autoScanPrompt: String? = null,
    onStartVoiceScan: () -> Unit = {},
    onBack: () -> Unit,
    onAnalyzeBitmap: (Bitmap?, String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isFullScreen by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var isTorchOn by remember { mutableStateOf(false) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var promptText by remember { mutableStateOf("Describe surroundings, detect objects, and extract visible OCR text.") }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val parsedHud = remember(visionAnalysis) { VisionHudParser.parse(visionAnalysis) }

    BackHandler(enabled = isFullScreen) {
        isFullScreen = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp ->
                capturedBitmap = bmp
                onAnalyzeBitmap(bmp, VisionHudParser.buildHudScannerPrompt(promptText))
            }
        }
    }

    fun triggerCaptureScan(customQuery: String = promptText) {
        val fullPrompt = VisionHudParser.buildHudScannerPrompt(customQuery)
        val capture = imageCaptureRef
        if (capture != null && hasCameraPermission) {
            capture.takePicture(
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val bmp = imageProxyToBitmap(image)
                        image.close()
                        capturedBitmap = bmp
                        onAnalyzeBitmap(bmp, fullPrompt)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        onAnalyzeBitmap(capturedBitmap, fullPrompt)
                    }
                }
            )
        } else {
            onAnalyzeBitmap(capturedBitmap, fullPrompt)
        }
    }

    DisposableEffect(Unit) {
        if (!startWithPicker && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        onDispose {
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
        }
    }

    // Bind / rebind CameraX whenever permission or lens facing changes
    LaunchedEffect(previewViewRef, hasCameraPermission, useFrontCamera, lifecycleOwner) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = pv.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                imageCaptureRef = capture
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()
                val boundCamera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture
                )
                cameraRef = boundCamera
                if (useFrontCamera) {
                    isTorchOn = false
                }
                boundCamera.cameraControl.enableTorch(isTorchOn && !useFrontCamera)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Keep CameraX Torch synchronized with UI toggle
    LaunchedEffect(cameraRef, isTorchOn, useFrontCamera) {
        val cam = cameraRef ?: return@LaunchedEffect
        runCatching {
            cam.cameraControl.enableTorch(isTorchOn && !useFrontCamera)
        }
    }

    // Auto-trigger live camera HUD scan when invoked via voice command
    LaunchedEffect(autoScanTriggerCount) {
        if (autoScanTriggerCount > 0) {
            val incoming = autoScanPrompt?.takeIf { it.isNotBlank() }
            if (incoming != null) {
                promptText = incoming
            }
            if (hasCameraPermission) {
                delay(420L)
                triggerCaptureScan(incoming ?: promptText)
            }
        }
    }

    if (isFullScreen && hasCameraPermission) {
        // EDGE-TO-EDGE FULL-SCREEN LIVE CAMERA HUD SCANNER
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx -> PreviewView(ctx).also { previewViewRef = it } },
                update = { pv -> if (previewViewRef !== pv) previewViewRef = pv },
                modifier = Modifier.fillMaxSize()
            )

            RoboticScannerHudOverlay(
                isScanning = isBusy,
                boxes = parsedHud.boxes,
                accentColor = palette.primary,
                warningColor = palette.warning,
                successColor = palette.success,
                modifier = Modifier.fillMaxSize()
            )

            // Top floating HUD toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.backgroundDeep.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, palette.glassBorder)
                ) {
                    IconButton(
                        onClick = { isFullScreen = false },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("camera_back_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primary
                        )
                    }
                }

                LiveSensorStatusPill(
                    label = if (isBusy) "SCANNING TARGET..." else "HUD SCANNER LIVE",
                    activeColor = if (isBusy) palette.warning else palette.success
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!useFrontCamera) {
                        HudCircleActionButton(
                            icon = if (isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = if (isTorchOn) "Turn torch off" else "Turn torch on",
                            highlighted = isTorchOn,
                            testTag = "toggle_torch_button",
                            onClick = { isTorchOn = !isTorchOn }
                        )
                    }
                    HudCircleActionButton(
                        icon = Icons.Rounded.Cameraswitch,
                        contentDescription = "Switch camera",
                        highlighted = useFrontCamera,
                        testTag = "flip_camera_button",
                        onClick = { useFrontCamera = !useFrontCamera }
                    )
                    HudCircleActionButton(
                        icon = Icons.Rounded.FullscreenExit,
                        contentDescription = "Exit full screen",
                        highlighted = true,
                        testTag = "toggle_fullscreen_camera_button",
                        onClick = { isFullScreen = false }
                    )
                }
            }

            // Bottom floating HUD analysis readout + capture/voice controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (parsedHud.cleanDisplayText.isNotBlank()) {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (parsedHud.boxes.isNotEmpty()) {
                                "HUD TARGETS DETECTED (${parsedHud.boxes.size})"
                            } else {
                                "HUD VISION TELEMETRY"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = parsedHud.cleanDisplayText,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FloatingActionButton(
                        onClick = onStartVoiceScan,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("voice_scan_button"),
                        shape = CircleShape,
                        containerColor = palette.secondary,
                        contentColor = palette.backgroundDeep
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Voice scan command")
                    }

                    Button(
                        onClick = { triggerCaptureScan() },
                        enabled = !isBusy,
                        modifier = Modifier
                            .height(54.dp)
                            .widthIn(min = 175.dp)
                            .testTag("capture_vision_button"),
                        shape = RoundedCornerShape(27.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.backgroundDeep
                        )
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = palette.backgroundDeep
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SCANNING...")
                        } else {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Capture and scan")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("SCAN FRAME")
                        }
                    }

                    FloatingActionButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("pick_photo_vision_button"),
                        shape = CircleShape,
                        containerColor = palette.backgroundSurface,
                        contentColor = palette.primary,
                        elevation = FloatingActionButtonDefaults.elevation(4.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick photo")
                    }
                }
            }
        }
        return
    }

    // STANDARD CAMERA VISION & HUD SCANNER VIEW
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.backgroundDeep, palette.backgroundSurface, palette.backgroundDeep)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primary
                        )
                    }
                    Text(
                        text = "HUD CAMERA VISION",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primary
                    )
                }
                if (hasCameraPermission) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiveSensorStatusPill(
                            label = if (isBusy) "SCANNING" else "CAM HUD",
                            activeColor = if (isBusy) palette.warning else palette.success
                        )
                        IconButton(
                            onClick = { isFullScreen = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toggle_fullscreen_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fullscreen,
                                contentDescription = "Enter full screen scanner",
                                tint = palette.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                item { GeminiApiStatusBanner(isKeyConfigured = isGeminiConfigured) }

                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        if (hasCameraPermission) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(310.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            ) {
                                AndroidView(
                                    factory = { ctx -> PreviewView(ctx).also { previewViewRef = it } },
                                    update = { pv -> if (previewViewRef !== pv) previewViewRef = pv },
                                    modifier = Modifier.fillMaxSize()
                                )

                                RoboticScannerHudOverlay(
                                    isScanning = isBusy,
                                    boxes = parsedHud.boxes,
                                    accentColor = palette.primary,
                                    warningColor = palette.warning,
                                    successColor = palette.success,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Compact overlay controls inside viewfinder corner
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!useFrontCamera) {
                                        HudCircleActionButton(
                                            icon = if (isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                            contentDescription = "Toggle flash torch",
                                            highlighted = isTorchOn,
                                            testTag = "toggle_torch_button",
                                            onClick = { isTorchOn = !isTorchOn }
                                        )
                                    }
                                    HudCircleActionButton(
                                        icon = Icons.Rounded.Cameraswitch,
                                        contentDescription = "Switch front or back camera",
                                        highlighted = useFrontCamera,
                                        testTag = "flip_camera_button",
                                        onClick = { useFrontCamera = !useFrontCamera }
                                    )
                                    HudCircleActionButton(
                                        icon = Icons.Rounded.Fullscreen,
                                        contentDescription = "Full screen camera HUD",
                                        highlighted = false,
                                        testTag = "card_fullscreen_camera_button",
                                        onClick = { isFullScreen = true }
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Camera permission is required for the live Robotic HUD Scanner. You can also analyze photos via Android Photo Picker without camera access.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Grant Camera Permission")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            label = { Text("HUD Scan / OCR / Object Query") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.primary,
                                unfocusedBorderColor = palette.glassBorder,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { triggerCaptureScan() },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("capture_vision_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = palette.backgroundDeep
                                )
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = "Capture and scan")
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Scan Frame", maxLines = 1)
                                }
                            }

                            OutlinedButton(
                                onClick = onStartVoiceScan,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("voice_scan_button")
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Voice scan", tint = palette.secondary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Voice", color = palette.secondary, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pick_photo_vision_button")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick photo", tint = palette.primary)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Gallery", color = palette.primary, maxLines = 1)
                            }
                        }
                    }
                }

                capturedBitmap?.let { bmp ->
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Captured / Selected Frame", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Captured frame for AI analysis",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }

                if (parsedHud.cleanDisplayText.isNotBlank()) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (parsedHud.boxes.isNotEmpty()) {
                                    "VISION INTELLIGENCE • ${parsedHud.boxes.size} TARGETS LOCKED"
                                } else {
                                    "VISION INTELLIGENCE OUTPUT"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = parsedHud.cleanDisplayText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudCircleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Surface(
        shape = CircleShape,
        color = if (highlighted) palette.primary.copy(alpha = 0.30f) else palette.backgroundDeep.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, if (highlighted) palette.primary else palette.glassBorder)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (highlighted) palette.primary else Color.White
            )
        }
    }
}

@Composable
private fun RoboticScannerHudOverlay(
    isScanning: Boolean,
    boxes: List<HudDetectionBox>,
    accentColor: Color,
    warningColor: Color,
    successColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hud_scanner")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isScanning) 1100 else 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_sweep"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reticle_pulse"
    )

    BoxWithConstraints(modifier = modifier) {
        val boxColor = if (isScanning) warningColor else successColor

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            // 1. Subtle telemetry grid
            val gridStep = 56.dp.toPx()
            val gridColor = accentColor.copy(alpha = 0.12f)
            var gx = gridStep
            while (gx < w) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = gridStep
            while (gy < h) {
                drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += gridStep
            }

            // 2. Outer HUD frame corner brackets
            val pad = 16.dp.toPx()
            val bracketLen = 28.dp.toPx()
            val frameColor = accentColor.copy(alpha = 0.78f)
            val strokePx = 2.6.dp.toPx()
            drawHudCornerBrackets(pad, pad, w - pad, h - pad, bracketLen, frameColor, strokePx)

            // 3. Central target scanner box + reticle
            val cx = w * 0.5f
            val cy = h * 0.5f
            val centerHalfW = w * 0.24f
            val centerHalfH = h * 0.18f
            val centerColor = (if (isScanning) warningColor else accentColor).copy(alpha = pulseAlpha)
            drawHudCornerBrackets(
                left = cx - centerHalfW,
                top = cy - centerHalfH,
                right = cx + centerHalfW,
                bottom = cy + centerHalfH,
                cornerLength = 18.dp.toPx(),
                color = centerColor,
                strokeWidth = 2.2.dp.toPx()
            )
            drawCircle(
                color = centerColor.copy(alpha = 0.65f),
                radius = 18.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawLine(centerColor, Offset(cx - 10.dp.toPx(), cy), Offset(cx + 10.dp.toPx(), cy), strokeWidth = 1.5.dp.toPx())
            drawLine(centerColor, Offset(cx, cy - 10.dp.toPx()), Offset(cx, cy + 10.dp.toPx()), strokeWidth = 1.5.dp.toPx())

            // 4. Animated sweeping laser scanline
            val scanY = h * scanProgress
            val beamColor = if (isScanning) warningColor else accentColor
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, beamColor.copy(alpha = 0.92f), Color.Transparent)
                ),
                start = Offset(pad, scanY),
                end = Offset(w - pad, scanY),
                strokeWidth = if (isScanning) 3.2.dp.toPx() else 2.0.dp.toPx()
            )

            // 5. Parsed object detection bounding boxes
            boxes.forEach { box ->
                val left = (box.leftNorm * w).coerceIn(8f, w - 32f)
                val top = (box.topNorm * h).coerceIn(8f, h - 32f)
                val right = (box.rightNorm * w).coerceIn(left + 28f, w - 8f)
                val bottom = (box.bottomNorm * h).coerceIn(top + 28f, h - 8f)

                drawRoundRect(
                    color = boxColor.copy(alpha = 0.14f),
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )
                drawRoundRect(
                    color = boxColor.copy(alpha = 0.55f),
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawHudCornerBrackets(
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom,
                    cornerLength = 14.dp.toPx(),
                    color = boxColor,
                    strokeWidth = 2.6.dp.toPx()
                )
            }
        }

        // Render floating label pills on top of each detected bounding box
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        boxes.forEach { box ->
            val pillX = (box.leftNorm * widthPx).roundToInt().coerceIn(8, (widthPx - 140).roundToInt().coerceAtLeast(8))
            val pillY = (box.topNorm * heightPx - 26f).roundToInt().coerceIn(8, (heightPx - 32).roundToInt().coerceAtLeast(8))
            Surface(
                modifier = Modifier.offset { IntOffset(pillX, pillY) },
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, boxColor)
            ) {
                Text(
                    text = box.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = boxColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHudCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerLength: Float,
    color: Color,
    strokeWidth: Float
) {
    val len = cornerLength.coerceAtMost((right - left) * 0.45f).coerceAtMost((bottom - top) * 0.45f)
    // Top-Left
    drawLine(color, Offset(left, top), Offset(left + len, top), strokeWidth)
    drawLine(color, Offset(left, top), Offset(left, top + len), strokeWidth)
    // Top-Right
    drawLine(color, Offset(right - len, top), Offset(right, top), strokeWidth)
    drawLine(color, Offset(right, top), Offset(right, top + len), strokeWidth)
    // Bottom-Left
    drawLine(color, Offset(left, bottom - len), Offset(left, bottom), strokeWidth)
    drawLine(color, Offset(left, bottom), Offset(left + len, bottom), strokeWidth)
    // Bottom-Right
    drawLine(color, Offset(right - len, bottom), Offset(right, bottom), strokeWidth)
    drawLine(color, Offset(right, bottom - len), Offset(right, bottom), strokeWidth)
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    val buffer = image.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val rotation = image.imageInfo.rotationDegrees
    if (rotation == 0) return raw
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
}
