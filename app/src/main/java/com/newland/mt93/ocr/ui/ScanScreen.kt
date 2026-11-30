package com.newland.mt93.ocr.ui

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.newland.mt93.ocr.camera.CameraController
import com.newland.mt93.ocr.camera.NormalizedCropRect
import com.newland.mt93.ocr.model.ProcessType
import com.newland.mt93.ocr.model.ScanStatus
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    uiState: ScanUiState,
    onProcessTypeChange: (ProcessType) -> Unit,
    onAimerModeChange: (AimerMode) -> Unit,
    onUpdateLiveAimer: (NormalizedCropRect) -> Unit,
    onLiveBoxesDetected: (List<NormalizedCropRect>) -> Unit,
    onCapturing: () -> Unit,
    onPhotoCaptured: (Bitmap) -> Unit,
    onCaptureError: (String) -> Unit,
    onAddCropRegion: () -> Unit,
    onUpdateCropRegion: (Int, NormalizedCropRect) -> Unit,
    onRemoveCropRegion: (Int) -> Unit,
    onProcessOcr: () -> Unit,
    onRetake: () -> Unit,
    onOpenRecords: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val cameraController = remember { CameraController(context) }
    var torchEnabled by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { cameraController.release() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MT93 Label Scanner") },
                actions = {
                    if (uiState.capturedBitmap == null) {
                        IconButton(onClick = {
                            torchEnabled = !torchEnabled
                            cameraController.setTorchEnabled(torchEnabled)
                        }) {
                            Icon(Icons.Default.FlashlightOn, contentDescription = "Toggle Torch")
                        }
                    }
                    IconButton(onClick = onOpenRecords) {
                        Icon(Icons.Default.History, contentDescription = "Scanned Records")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            StatusBanner(status = uiState.status, errorMessage = uiState.errorMessage)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black)
            ) {
                val captured = uiState.capturedBitmap
                if (captured == null) {
                    CameraPreviewBox(
                        cameraController = cameraController,
                        lifecycleOwner = lifecycleOwner,
                        onLiveBoxesDetected = onLiveBoxesDetected,
                        onError = onCaptureError
                    )

                    LiveLensOverlay(
                        aimerMode = uiState.aimerMode,
                        liveAimerRect = uiState.liveAimerRect,
                        liveDetectedBoxes = uiState.liveDetectedBoxes,
                        onUpdateLiveAimer = onUpdateLiveAimer
                    )

                    // Google Lens-style mode toggle pill floating at top of preview
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = uiState.aimerMode == AimerMode.MANUAL_FRAME,
                            onClick = { onAimerModeChange(AimerMode.MANUAL_FRAME) },
                            leadingIcon = {
                                Icon(Icons.Default.CropFree, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Aimer Frame") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                labelColor = Color.White,
                                iconColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = uiState.aimerMode == AimerMode.AUTO_DETECT,
                            onClick = { onAimerModeChange(AimerMode.AUTO_DETECT) },
                            leadingIcon = {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Auto-Detect") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                labelColor = Color.White,
                                iconColor = Color.White
                            )
                        )
                    }
                } else {
                    CropOverlayPreview(
                        bitmap = captured,
                        cropRegions = uiState.cropRegions,
                        onUpdateRegion = onUpdateCropRegion
                    )
                }

                if (uiState.status == ScanStatus.CAPTURING ||
                    uiState.status == ScanStatus.PROCESSING_OCR
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (uiState.status == ScanStatus.CAPTURING) {
                                    "Capturing..."
                                } else {
                                    "Running on-device OCR..."
                                },
                                color = Color.White
                            )
                        }
                    }
                }
            }

            BottomScanControls(
                hasCapturedImage = uiState.capturedBitmap != null,
                processType = uiState.processType,
                cropCount = uiState.cropRegions.size,
                isBusy = uiState.status == ScanStatus.CAPTURING ||
                    uiState.status == ScanStatus.PROCESSING_OCR,
                onProcessTypeChange = onProcessTypeChange,
                onCapture = {
                    onCapturing()
                    scope.launch {
                        try {
                            val bmp = cameraController.captureBitmap()
                            onPhotoCaptured(bmp)
                        } catch (t: Throwable) {
                            onCaptureError(t.message ?: "Capture failed.")
                        }
                    }
                },
                onRetake = onRetake,
                onAddCrop = onAddCropRegion,
                onRemoveLastCrop = {
                    if (uiState.cropRegions.isNotEmpty()) {
                        onRemoveCropRegion(uiState.cropRegions.lastIndex)
                    }
                },
                onScan = onProcessOcr
            )
        }
    }
}

@Composable
private fun LiveLensOverlay(
    aimerMode: AimerMode,
    liveAimerRect: NormalizedCropRect,
    liveDetectedBoxes: List<NormalizedCropRect>,
    onUpdateLiveAimer: (NormalizedCropRect) -> Unit
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
    ) {
        if (aimerMode == AimerMode.MANUAL_FRAME && boxSize.width > 0 && boxSize.height > 0) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(liveAimerRect, boxSize) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val nx = change.position.x / boxSize.width
                            val ny = change.position.y / boxSize.height
                            val dx = dragAmount.x / boxSize.width
                            val dy = dragAmount.y / boxSize.height

                            val nearLeft = abs(nx - liveAimerRect.left) < 0.08f
                            val nearRight = abs(nx - liveAimerRect.right) < 0.08f
                            val nearTop = abs(ny - liveAimerRect.top) < 0.08f
                            val nearBottom = abs(ny - liveAimerRect.bottom) < 0.08f

                            val updated = when {
                                nearLeft || nearRight || nearTop || nearBottom -> liveAimerRect.copy(
                                    left = if (nearLeft) liveAimerRect.left + dx else liveAimerRect.left,
                                    right = if (nearRight) liveAimerRect.right + dx else liveAimerRect.right,
                                    top = if (nearTop) liveAimerRect.top + dy else liveAimerRect.top,
                                    bottom = if (nearBottom) liveAimerRect.bottom + dy else liveAimerRect.bottom
                                )
                                else -> liveAimerRect.copy(
                                    left = liveAimerRect.left + dx,
                                    right = liveAimerRect.right + dx,
                                    top = liveAimerRect.top + dy,
                                    bottom = liveAimerRect.bottom + dy
                                )
                            }
                            onUpdateLiveAimer(updated)
                        }
                    }
            ) {
                val leftPx = liveAimerRect.left * size.width
                val topPx = liveAimerRect.top * size.height
                val rightPx = liveAimerRect.right * size.width
                val bottomPx = liveAimerRect.bottom * size.height

                // Dim outside the aimer frame
                val scrim = Color.Black.copy(alpha = 0.42f)
                drawRect(scrim, Offset.Zero, Size(size.width, topPx))
                drawRect(scrim, Offset(0f, bottomPx), Size(size.width, size.height - bottomPx))
                drawRect(scrim, Offset(0f, topPx), Size(leftPx, bottomPx - topPx))
                drawRect(scrim, Offset(rightPx, topPx), Size(size.width - rightPx, bottomPx - topPx))

                drawLensCorners(
                    left = leftPx,
                    top = topPx,
                    right = rightPx,
                    bottom = bottomPx,
                    color = Color(0xFF00E5FF)
                )
            }
        } else if (aimerMode == AimerMode.AUTO_DETECT) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                liveDetectedBoxes.forEach { box ->
                    drawLensCorners(
                        left = box.left * size.width,
                        top = box.top * size.height,
                        right = box.right * size.width,
                        bottom = box.bottom * size.height,
                        color = Color(0xFF76FF03)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawLensCorners(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color
) {
    val cornerLen = minOf(right - left, bottom - top) * 0.18f
    val stroke = Stroke(width = 7f, cap = StrokeCap.Round)
    val path = Path().apply {
        // Top-left
        moveTo(left, top + cornerLen)
        lineTo(left, top)
        lineTo(left + cornerLen, top)
        // Top-right
        moveTo(right - cornerLen, top)
        lineTo(right, top)
        lineTo(right, top + cornerLen)
        // Bottom-right
        moveTo(right, bottom - cornerLen)
        lineTo(right, bottom)
        lineTo(right - cornerLen, bottom)
        // Bottom-left
        moveTo(left + cornerLen, bottom)
        lineTo(left, bottom)
        lineTo(left, bottom - cornerLen)
    }
    drawPath(path = path, color = color, style = stroke)
}

@Composable
private fun StatusBanner(status: ScanStatus, errorMessage: String?) {
    val (bg, text) = when {
        errorMessage != null -> MaterialTheme.colorScheme.errorContainer to errorMessage
        status == ScanStatus.IDLE -> MaterialTheme.colorScheme.primaryContainer to
            "Align label in frame or switch to Auto-Detect, then tap Capture"
        status == ScanStatus.CAPTURING -> MaterialTheme.colorScheme.secondaryContainer to
            "Capturing high-clarity image..."
        status == ScanStatus.CROPPING -> MaterialTheme.colorScheme.primaryContainer to
            "Adjust crop box(es) if needed, then tap Scan Label(s)"
        status == ScanStatus.PROCESSING_OCR -> MaterialTheme.colorScheme.secondaryContainer to
            "Extracting text with Google ML Kit (offline)..."
        status == ScanStatus.READY_FOR_REVIEW -> MaterialTheme.colorScheme.primaryContainer to
            "Extraction complete"
        else -> MaterialTheme.colorScheme.errorContainer to "Error"
    }

    Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun CameraPreviewBox(
    cameraController: CameraController,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onLiveBoxesDetected: (List<NormalizedCropRect>) -> Unit,
    onError: (String) -> Unit
) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FIT_CENTER
                setOnTouchListener { view, event ->
                    if (event.action == MotionEvent.ACTION_UP) {
                        cameraController.focusAt(this, event.x, event.y)
                        view.performClick()
                    }
                    true
                }
                cameraController.bindToPreview(
                    lifecycleOwner = lifecycleOwner,
                    previewView = this,
                    onLiveBoxesDetected = onLiveBoxesDetected,
                    onError = { err -> onError("Camera init error: ${err.message}") }
                )
            }
        }
    )
}

@Composable
private fun CropOverlayPreview(
    bitmap: Bitmap,
    cropRegions: List<NormalizedCropRect>,
    onUpdateRegion: (Int, NormalizedCropRect) -> Unit
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val palette = listOf(Color(0xFF00E5FF), Color(0xFFFFD600), Color(0xFF76FF03), Color(0xFFFF6E40))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Captured label preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        if (cropRegions.isNotEmpty() && boxSize.width > 0 && boxSize.height > 0) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cropRegions, boxSize) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val nx = change.position.x / boxSize.width
                            val ny = change.position.y / boxSize.height
                            val dx = dragAmount.x / boxSize.width
                            val dy = dragAmount.y / boxSize.height

                            val targetIndex = cropRegions.indexOfLast { r ->
                                nx in (r.left - 0.08f)..(r.right + 0.08f) &&
                                    ny in (r.top - 0.08f)..(r.bottom + 0.08f)
                            }
                            if (targetIndex >= 0) {
                                val r = cropRegions[targetIndex]
                                val nearLeft = abs(nx - r.left) < 0.08f
                                val nearRight = abs(nx - r.right) < 0.08f
                                val nearTop = abs(ny - r.top) < 0.08f
                                val nearBottom = abs(ny - r.bottom) < 0.08f

                                val updated = when {
                                    nearLeft || nearRight || nearTop || nearBottom -> r.copy(
                                        left = if (nearLeft) r.left + dx else r.left,
                                        right = if (nearRight) r.right + dx else r.right,
                                        top = if (nearTop) r.top + dy else r.top,
                                        bottom = if (nearBottom) r.bottom + dy else r.bottom
                                    )
                                    else -> r.copy(
                                        left = r.left + dx,
                                        right = r.right + dx,
                                        top = r.top + dy,
                                        bottom = r.bottom + dy
                                    )
                                }
                                onUpdateRegion(targetIndex, updated)
                            }
                        }
                    }
            ) {
                cropRegions.forEachIndexed { idx, rect ->
                    val color = palette[idx % palette.size]
                    val leftPx = rect.left * size.width
                    val topPx = rect.top * size.height
                    val wPx = (rect.right - rect.left) * size.width
                    val hPx = (rect.bottom - rect.top) * size.height
                    drawRect(
                        color = color,
                        topLeft = Offset(leftPx, topPx),
                        size = Size(wPx, hPx),
                        style = Stroke(width = 5f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BottomScanControls(
    hasCapturedImage: Boolean,
    processType: ProcessType,
    cropCount: Int,
    isBusy: Boolean,
    onProcessTypeChange: (ProcessType) -> Unit,
    onCapture: () -> Unit,
    onRetake: () -> Unit,
    onAddCrop: () -> Unit,
    onRemoveLastCrop: () -> Unit,
    onScan: () -> Unit
) {
    Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        if (!hasCapturedImage) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Process:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    SingleChoiceSegmentedButtonRow {
                        ProcessType.entries.forEachIndexed { index, type ->
                            SegmentedButton(
                                selected = processType == type,
                                onClick = { onProcessTypeChange(type) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ProcessType.entries.size
                                )
                            ) {
                                Text(type.label)
                            }
                        }
                    }
                }

                Button(
                    onClick = onCapture,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Capture (${processType.label})")
                }
            }
        } else {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddCrop,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (cropCount == 0) "Crop / Multi" else "Add Crop ($cropCount)")
                    }
                    if (cropCount > 0) {
                        OutlinedButton(
                            onClick = onRemoveLastCrop,
                            enabled = !isBusy
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove last crop")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetake,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retake")
                    }
                    Button(
                        onClick = onScan,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.Scanner, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (cropCount > 1) "Scan $cropCount Crops" else "Scan Label(s)")
                    }
                }
            }
        }
    }
}
