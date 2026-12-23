package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.CodeGenerator
import com.example.core.ParsedScanPayload
import com.example.core.ScannerPayloadParser
import com.example.core.SoundFxManager
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SuccessGreen
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private enum class ScanMode(val label: String) {
    ALL("All"),
    QR("QR Code"),
    BARCODE("Barcode")
}

private data class RecentScanEntry(
    val code: String,
    val formatLabel: String
)

private fun buildBarcodeScanner(mode: ScanMode): BarcodeScanner {
    val builder = BarcodeScannerOptions.Builder()
    when (mode) {
        ScanMode.ALL -> builder.setBarcodeFormats(
            Barcode.FORMAT_QR_CODE,
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_CODE_93,
            Barcode.FORMAT_ITF,
            Barcode.FORMAT_DATA_MATRIX,
            Barcode.FORMAT_AZTEC,
            Barcode.FORMAT_PDF417,
            Barcode.FORMAT_CODABAR
        )
        ScanMode.QR -> builder.setBarcodeFormats(
            Barcode.FORMAT_QR_CODE,
            Barcode.FORMAT_DATA_MATRIX,
            Barcode.FORMAT_AZTEC
        )
        ScanMode.BARCODE -> builder.setBarcodeFormats(
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_CODE_93,
            Barcode.FORMAT_ITF,
            Barcode.FORMAT_CODABAR
        )
    }
    return BarcodeScanning.getClient(builder.build())
}

@OptIn(ExperimentalGetImage::class)
@Composable
fun BarcodeScannerDialog(
    title: String = "Scan Barcode",
    subtitle: String = "Align barcode or QR code inside the frame",
    allowBatchMode: Boolean = false,
    onDismiss: () -> Unit,
    onPayloadScanned: ((payload: ParsedScanPayload, isBatch: Boolean) -> Unit)? = null,
    onBarcodeScanned: (code: String, isBatch: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var scanMode by remember { mutableStateOf(ScanMode.ALL) }
    var batchMode by remember { mutableStateOf(allowBatchMode) }
    var sfxEnabled by remember { mutableStateOf(SoundFxManager.isEnabled(context)) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var torchOn by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(4f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var manualCode by remember { mutableStateOf("") }
    var lastCode by remember { mutableStateOf("") }
    var lastFormatLabel by remember { mutableStateOf("CODE") }
    var lastScanTime by remember { mutableLongStateOf(0L) }
    var flashLocked by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isWarningBanner by remember { mutableStateOf(false) }
    var isScanningGallery by remember { mutableStateOf(false) }
    var scannedCount by remember { mutableIntStateOf(0) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTapId by remember { mutableIntStateOf(0) }
    val recentScans = remember { mutableStateListOf<RecentScanEntry>() }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanners = remember {
        mapOf(
            ScanMode.ALL to buildBarcodeScanner(ScanMode.ALL),
            ScanMode.QR to buildBarcodeScanner(ScanMode.QR),
            ScanMode.BARCODE to buildBarcodeScanner(ScanMode.BARCODE)
        )
    }
    val activeScanner by rememberUpdatedState(scanners.getValue(scanMode))

    val currentBatchMode by rememberUpdatedState(batchMode)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnScanned by rememberUpdatedState(onBarcodeScanned)
    val currentOnPayloadScanned by rememberUpdatedState(onPayloadScanned)
    val currentSfxEnabled by rememberUpdatedState(sfxEnabled)

    val handleDetected: (String, Int, String, Boolean) -> Unit = { raw, mlKitFormat, formatLabel, forceManual ->
        val rawTrimmed = raw.trim()
        val now = System.currentTimeMillis()
        val isDuplicate = !forceManual && rawTrimmed == lastCode && (now - lastScanTime) < 1200L
        if (rawTrimmed.isNotEmpty() && !isDuplicate) {
            lastCode = rawTrimmed
            lastScanTime = now

            val parsed = ScannerPayloadParser.parse(rawTrimmed, mlKitFormat)
            when (parsed) {
                is ParsedScanPayload.PaymentOrUrl -> {
                    isWarningBanner = true
                    statusBanner = parsed.summary
                    if (currentSfxEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        SoundFxManager.playError(context)
                    }
                    currentOnPayloadScanned?.invoke(parsed, currentBatchMode)
                }
                is ParsedScanPayload.UnknownQr -> {
                    isWarningBanner = true
                    statusBanner = "Ignored non-product QR: ${parsed.summary}"
                    if (currentSfxEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        SoundFxManager.playError(context)
                    }
                    currentOnPayloadScanned?.invoke(parsed, currentBatchMode)
                }
                is ParsedScanPayload.StockTransferSlip -> {
                    lastFormatLabel = "TRANSFER"
                    flashLocked = true
                    isWarningBanner = false
                    statusBanner = null
                    if (currentSfxEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        SoundFxManager.playScanBeep(context)
                    }
                    val handler = currentOnPayloadScanned
                    if (handler != null) {
                        handler(parsed, currentBatchMode)
                        if (!currentBatchMode) currentOnDismiss()
                    } else {
                        isWarningBanner = true
                        statusBanner = "Transfer slip ${parsed.slipId} (${parsed.itemsSummary}) detected."
                    }
                }
                is ParsedScanPayload.StructuredProductQr -> {
                    lastFormatLabel = parsed.formatLabel
                    scannedCount += 1
                    flashLocked = true
                    isWarningBanner = false
                    statusBanner = null
                    recentScans.removeAll { it.code.equals(parsed.code, ignoreCase = true) }
                    recentScans.add(0, RecentScanEntry(parsed.code, parsed.formatLabel))
                    if (recentScans.size > 5) recentScans.removeAt(recentScans.lastIndex)
                    if (currentSfxEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        SoundFxManager.playScanBeep(context)
                    }
                    val handler = currentOnPayloadScanned
                    if (handler != null) {
                        handler(parsed, currentBatchMode)
                    } else {
                        currentOnScanned(parsed.code, currentBatchMode)
                    }
                    if (!currentBatchMode) currentOnDismiss()
                }
                is ParsedScanPayload.ProductBarcode -> {
                    lastFormatLabel = formatLabel
                    scannedCount += 1
                    flashLocked = true
                    isWarningBanner = false
                    statusBanner = null
                    recentScans.removeAll { it.code.equals(parsed.code, ignoreCase = true) }
                    recentScans.add(0, RecentScanEntry(parsed.code, formatLabel))
                    if (recentScans.size > 5) recentScans.removeAt(recentScans.lastIndex)
                    if (currentSfxEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        SoundFxManager.playScanBeep(context)
                    }
                    val handler = currentOnPayloadScanned
                    if (handler != null) {
                        handler(parsed, currentBatchMode)
                    } else {
                        currentOnScanned(parsed.code, currentBatchMode)
                    }
                    if (!currentBatchMode) currentOnDismiss()
                }
            }
        }
    }

    val currentHandleDetected by rememberUpdatedState(handleDetected)

    // Zero-permission Android Photo Picker for scanning QR / barcodes from gallery images
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isScanningGallery = true
        statusBanner = null
        try {
            val image = InputImage.fromFilePath(context, uri)
            scanners.getValue(ScanMode.ALL).process(image)
                .addOnSuccessListener { barcodes ->
                    val hit = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                    if (hit != null && !hit.rawValue.isNullOrBlank()) {
                        handleDetected(
                            hit.rawValue!!,
                            hit.format,
                            CodeGenerator.formatBarcodeTypeLabel(hit.format),
                            true
                        )
                    } else {
                        isWarningBanner = false
                        if (currentSfxEnabled) SoundFxManager.playError(context)
                        statusBanner = "No QR code or barcode found in selected image."
                    }
                }
                .addOnFailureListener {
                    SoundFxManager.playError(context)
                    statusBanner = "Could not read selected image."
                }
                .addOnCompleteListener {
                    isScanningGallery = false
                }
        } catch (_: Exception) {
            isScanningGallery = false
            SoundFxManager.playError(context)
            statusBanner = "Unable to open image for scanning."
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraRef?.cameraControl?.enableTorch(false)
            } catch (_: Throwable) {}
            scanners.values.forEach { scanner ->
                try {
                    scanner.close()
                } catch (_: Throwable) {}
            }
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(flashLocked) {
        if (flashLocked) {
            delay(550)
            flashLocked = false
        }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(3000)
            statusBanner = null
        }
    }

    LaunchedEffect(focusTapId) {
        if (focusTapOffset != null) {
            delay(900)
            focusTapOffset = null
        }
    }

    // Bind / rebind CameraX when lensFacing or camera permission changes
    LaunchedEffect(hasCameraPermission, lensFacing, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect
        cameraError = null
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                val preferredSelector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()
                val selectorToUse = if (provider.hasCamera(preferredSelector)) {
                    preferredSelector
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = pv.surfaceProvider
                }
                val resSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage != null) {
                        val input = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees
                        )
                        activeScanner.process(input)
                            .addOnSuccessListener { barcodes ->
                                val hit = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                                val value = hit?.rawValue
                                if (!value.isNullOrBlank() && hit != null) {
                                    val fmt = CodeGenerator.formatBarcodeTypeLabel(hit.format)
                                    val mlFormat = hit.format
                                    pv.post { currentHandleDetected(value, mlFormat, fmt, false) }
                                }
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                            }
                    } else {
                        imageProxy.close()
                    }
                }
                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selectorToUse,
                    preview,
                    analysis
                )
                cameraRef = camera
                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                torchOn = false
                val zState = camera.cameraInfo.zoomState.value
                minZoomRatio = zState?.minZoomRatio ?: 1f
                maxZoomRatio = (zState?.maxZoomRatio ?: 4f).coerceAtMost(8f)
                zoomRatio = (zState?.zoomRatio ?: 1f).coerceIn(minZoomRatio, maxZoomRatio)
            } catch (e: Exception) {
                cameraError = e.localizedMessage ?: "Unable to start camera preview."
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val applyZoom: (Float) -> Unit = { target ->
        val clamped = target.coerceIn(minZoomRatio, maxZoomRatio)
        zoomRatio = clamped
        try {
            cameraRef?.cameraControl?.setZoomRatio(clamped)
        } catch (_: Throwable) {}
    }

    val targetReticleWidth by animateDpAsState(
        targetValue = when (scanMode) {
            ScanMode.ALL -> 264.dp
            ScanMode.QR -> 228.dp
            ScanMode.BARCODE -> 296.dp
        },
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.82f),
        label = "reticle_w"
    )
    val targetReticleHeight by animateDpAsState(
        targetValue = when (scanMode) {
            ScanMode.ALL -> 208.dp
            ScanMode.QR -> 228.dp
            ScanMode.BARCODE -> 152.dp
        },
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.82f),
        label = "reticle_h"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF061014))
        ) {
            if (hasCameraPermission && cameraError == null) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                            previewViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, gestureZoom, _ ->
                                if (gestureZoom != 1f) {
                                    applyZoom(zoomRatio * gestureZoom)
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val pv = previewViewRef ?: return@detectTapGestures
                                val cam = cameraRef ?: return@detectTapGestures
                                focusTapOffset = offset
                                focusTapId += 1
                                try {
                                    val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                                    val action = FocusMeteringAction.Builder(
                                        point,
                                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                    )
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    cam.cameraControl.startFocusAndMetering(action)
                                } catch (_: Throwable) {}
                            }
                        }
                )

                // Darkened scrim with clear reticle cutout + animated corners & laser
                ScannerReticleOverlay(
                    reticleWidth = targetReticleWidth,
                    reticleHeight = targetReticleHeight,
                    isLocked = flashLocked,
                    isQrMode = scanMode == ScanMode.QR,
                    modifier = Modifier.fillMaxSize()
                )

                // Tap-to-focus visual ring
                val tapOffset = focusTapOffset
                if (tapOffset != null) {
                    val ringPx = with(LocalDensity.current) { 56.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (tapOffset.x - ringPx / 2f).roundToInt(),
                                    (tapOffset.y - ringPx / 2f).roundToInt()
                                )
                            }
                            .size(56.dp)
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(
                                color = Color(0xFF9DF8CC),
                                style = Stroke(width = 2.dp.toPx())
                            )
                            drawCircle(
                                color = Color(0xFF9DF8CC).copy(alpha = 0.2f),
                                radius = size.minDimension * 0.22f
                            )
                        }
                    }
                }
            } else {
                // Permission or Camera Unavailable Fallback
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PrimaryTeal.copy(alpha = 0.22f),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = null,
                                tint = Color(0xFF9DF8CC),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Text(
                        text = if (cameraError != null) "Camera Unavailable" else "Camera Permission Required",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = cameraError ?: "Allow camera access to scan QR codes and barcodes, pick an image from Gallery, or enter a code below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!hasCameraPermission) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Grant Camera")
                            }
                        }
                        Button(
                            onClick = {
                                galleryPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.height(48.dp).testTag("scanner_gallery_fallback_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Gallery")
                        }
                    }
                }
            }

            // Top Controls Bar + Mode Selector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("scanner_close_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close scanner", tint = Color.White)
                            }
                        }
                        Column {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Sound / Haptic feedback toggle
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            IconButton(
                                onClick = {
                                    sfxEnabled = !sfxEnabled
                                    SoundFxManager.setEnabled(context, sfxEnabled)
                                },
                                modifier = Modifier.testTag("scanner_sound_toggle")
                            ) {
                                Icon(
                                    if (sfxEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = if (sfxEnabled) "Mute scanner beep" else "Enable scanner beep",
                                    tint = if (sfxEnabled) Color(0xFF9DF8CC) else Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }

                        // Scan from Gallery (zero storage permissions via Photo Picker)
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                            IconButton(
                                onClick = {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isScanningGallery,
                                modifier = Modifier.testTag("scanner_gallery_button")
                            ) {
                                if (isScanningGallery) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF9DF8CC),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.PhotoLibrary,
                                        contentDescription = "Scan QR or barcode from gallery",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        if (hasCameraPermission && cameraError == null) {
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                                IconButton(
                                    onClick = {
                                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                            CameraSelector.LENS_FACING_FRONT
                                        } else {
                                            CameraSelector.LENS_FACING_BACK
                                        }
                                    },
                                    modifier = Modifier.testTag("scanner_camera_switch_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Cameraswitch,
                                        contentDescription = "Switch camera",
                                        tint = Color.White
                                    )
                                }
                            }

                            if (hasFlashUnit) {
                                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                                    IconButton(
                                        onClick = {
                                            torchOn = !torchOn
                                            try {
                                                cameraRef?.cameraControl?.enableTorch(torchOn)
                                            } catch (_: Throwable) {}
                                        },
                                        modifier = Modifier.testTag("scanner_torch_button")
                                    ) {
                                        Icon(
                                            if (torchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                            contentDescription = "Toggle flashlight",
                                            tint = if (torchOn) Color(0xFFFFE082) else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Scan Mode Segmented Chips: All / QR Code / Barcode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScanMode.entries.forEach { mode ->
                                val selected = scanMode == mode
                                Surface(
                                    onClick = { scanMode = mode },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) PrimaryTeal else Color.Transparent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("scanner_mode_${mode.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = when (mode) {
                                                ScanMode.ALL -> Icons.Filled.QrCodeScanner
                                                ScanMode.QR -> Icons.Filled.QrCode2
                                                ScanMode.BARCODE -> Icons.Filled.ViewWeek
                                            },
                                            contentDescription = null,
                                            tint = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.85f),
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Zoom Pill + Scan Feedback Pills positioned below the reticle
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = (targetReticleHeight + 86.dp).coerceAtLeast(250.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasCameraPermission && cameraError == null && maxZoomRatio >= 1.5f) {
                    val zoomSteps = remember(maxZoomRatio) {
                        listOf(1f, 2f, 3f).filter { it <= maxZoomRatio + 0.05f }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            zoomSteps.forEach { step ->
                                val isActive = kotlin.math.abs(zoomRatio - step) < 0.35f
                                Surface(
                                    onClick = { applyZoom(step) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isActive) Color.White.copy(alpha = 0.24f) else Color.Transparent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("scanner_zoom_${step.toInt()}x")
                                ) {
                                    Text(
                                        text = "${step.toInt()}×",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActive) Color(0xFF9DF8CC) else Color.White.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = flashLocked && lastCode.isNotBlank(),
                    enter = fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.9f),
                    exit = fadeOut(tween(220)) + scaleOut(tween(180), targetScale = 0.94f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SuccessGreen,
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = lastFormatLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = lastCode,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = statusBanner != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(250))
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isWarningBanner) Color(0xFFE65100).copy(alpha = 0.94f) else Color(0xFFB3261E).copy(alpha = 0.92f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = statusBanner.orEmpty(),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Bottom Controls: Recent Scans + Batch Mode + Manual Input
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                color = Color(0xFF0E1D23).copy(alpha = 0.95f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (allowBatchMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = batchMode,
                                onClick = { batchMode = !batchMode },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryTeal,
                                    selectedLabelColor = Color.White,
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                ),
                                label = {
                                    Text(if (batchMode) "Batch Scan ON (Multi-Item)" else "Single Scan Mode")
                                },
                                modifier = Modifier.testTag("scanner_batch_toggle")
                            )
                            if (scannedCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = PrimaryTeal.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, Color(0xFF9DF8CC).copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        "$scannedCount scanned",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFF9DF8CC),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        if (recentScans.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                recentScans.forEach { entry ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = entry.formatLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF9DF8CC),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = entry.code.take(18),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.9f),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val submitManual: () -> Unit = {
                            val code = manualCode.trim()
                            if (code.isNotEmpty()) {
                                manualCode = ""
                                handleDetected(code, Barcode.FORMAT_UNKNOWN, "MANUAL", true)
                            }
                        }
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            placeholder = {
                                Text(
                                    "Enter barcode, QR text or SKU",
                                    color = Color.White.copy(alpha = 0.58f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.QrCodeScanner,
                                    contentDescription = null,
                                    tint = Color(0xFF9DF8CC)
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitManual() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF9DF8CC),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scanner_manual_input")
                        )
                        Button(
                            onClick = submitManual,
                            enabled = manualCode.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("scanner_manual_submit")
                        ) {
                            Text("Use")
                        }
                    }

                    if (allowBatchMode && batchMode) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("scanner_done_button")
                        ) {
                            Text(if (scannedCount > 0) "Done ($scannedCount added)" else "Done Scanning")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerReticleOverlay(
    reticleWidth: Dp,
    reticleHeight: Dp,
    isLocked: Boolean,
    isQrMode: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "scanner_laser")
    val laserProgress by infinite.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_y"
    )
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )
    val frameColor by animateColorAsState(
        targetValue = if (isLocked) SuccessGreen else Color(0xFF4DE0EE),
        animationSpec = tween(180),
        label = "frame_color"
    )

    Canvas(modifier = modifier) {
        val rw = reticleWidth.toPx()
        val rh = reticleHeight.toPx()
        val left = (size.width - rw) / 2f
        val top = (size.height - rh) / 2f
        val right = left + rw
        val bottom = top + rh

        // 4 surrounding dimmed scrim rects — safe across all API levels (no BlendMode clipping glitches)
        val scrim = Color(0xFF040A0D).copy(alpha = 0.58f)
        drawRect(scrim, topLeft = Offset(0f, 0f), size = ComposeSize(size.width, top.coerceAtLeast(0f)))
        drawRect(scrim, topLeft = Offset(0f, bottom), size = ComposeSize(size.width, (size.height - bottom).coerceAtLeast(0f)))
        drawRect(scrim, topLeft = Offset(0f, top), size = ComposeSize(left.coerceAtLeast(0f), rh))
        drawRect(scrim, topLeft = Offset(right, top), size = ComposeSize((size.width - right).coerceAtLeast(0f), rh))

        val stroke = 4.dp.toPx()
        val corner = if (isQrMode) 34.dp.toPx() else 28.dp.toPx()
        val radius = 16.dp.toPx()

        // Subtle inner frame border
        drawRoundRect(
            color = frameColor.copy(alpha = 0.35f),
            topLeft = Offset(left, top),
            size = ComposeSize(rw, rh),
            style = Stroke(width = 1.5.dp.toPx()),
            cornerRadius = CornerRadius(radius, radius)
        )

        // Subtle corner guide markers for QR mode
        if (isQrMode) {
            val dotColor = Color(0xFF9DF8CC).copy(alpha = 0.25f)
            val m = 22.dp.toPx()
            val sq = 22.dp.toPx()
            drawRoundRect(dotColor, Offset(left + m, top + m), ComposeSize(sq, sq), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
            drawRoundRect(dotColor, Offset(right - m - sq, top + m), ComposeSize(sq, sq), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
            drawRoundRect(dotColor, Offset(left + m, bottom - m - sq), ComposeSize(sq, sq), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
        }

        // 4 bold animated corners
        val cColor = frameColor.copy(alpha = if (isLocked) 1f else glowAlpha)
        // Top-left
        drawLine(cColor, Offset(left, top + corner), Offset(left, top), stroke, StrokeCap.Round)
        drawLine(cColor, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
        // Top-right
        drawLine(cColor, Offset(right - corner, top), Offset(right, top), stroke, StrokeCap.Round)
        drawLine(cColor, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
        // Bottom-left
        drawLine(cColor, Offset(left, bottom - corner), Offset(left, bottom), stroke, StrokeCap.Round)
        drawLine(cColor, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
        // Bottom-right
        drawLine(cColor, Offset(right - corner, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
        drawLine(cColor, Offset(right, bottom - corner), Offset(right, bottom), stroke, StrokeCap.Round)

        // Sweeping laser scan line
        val y = top + rh * laserProgress
        val laserColor = if (isLocked) SuccessGreen else Color(0xFF4DE0EE)
        drawLine(
            color = laserColor,
            start = Offset(left + 14.dp.toPx(), y),
            end = Offset(right - 14.dp.toPx(), y),
            strokeWidth = 2.8.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = laserColor.copy(alpha = 0.25f),
            start = Offset(left + 10.dp.toPx(), y),
            end = Offset(right - 10.dp.toPx(), y),
            strokeWidth = 10.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
