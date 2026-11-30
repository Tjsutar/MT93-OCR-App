package com.newland.mt93.ocr.ui

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import com.newland.mt93.ocr.camera.LiveAnalysisResult
import com.newland.mt93.ocr.camera.NormalizedCropRect
import com.newland.mt93.ocr.model.LabelTemplate
import com.newland.mt93.ocr.model.ProcessType
import com.newland.mt93.ocr.model.ScanStatus
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class DragHandle {
    LEFT, RIGHT, TOP, BOTTOM,
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT,
    MOVE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    uiState: ScanUiState,
    autoCaptureTrigger: SharedFlow<Unit>,
    onProcessTypeChange: (ProcessType) -> Unit,
    onAimerModeChange: (AimerMode) -> Unit,
    onAutoCaptureChange: (Boolean) -> Unit,
    onUpdateLiveAimer: (NormalizedCropRect) -> Unit,
    onLiveAnalysis: (LiveAnalysisResult) -> Unit,
    onSelectTemplate: (LabelTemplate) -> Unit,
    onSaveCustomTemplate: (LabelTemplate) -> Unit,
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
    var showTemplateDialog by remember { mutableStateOf(false) }
    var showAddTemplateDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { cameraController.release() }
    }

    LaunchedEffect(autoCaptureTrigger) {
        autoCaptureTrigger.collect {
            if (uiState.status == ScanStatus.IDLE) {
                onCapturing()
                try {
                    val bmp = cameraController.captureBitmap()
                    onPhotoCaptured(bmp)
                    onProcessOcr()
                } catch (t: Throwable) {
                    onCaptureError(t.message ?: "Auto-capture failed.")
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MT93 Label Scanner") },
                actions = {
                    IconButton(onClick = { showTemplateDialog = true }) {
                        Icon(Icons.Default.Layers, contentDescription = "Select Template")
                    }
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
            StatusBanner(
                status = uiState.status,
                liveReadQuality = uiState.liveReadQuality,
                autoCaptureEnabled = uiState.autoCaptureEnabled,
                selectedTemplateName = uiState.selectedTemplate.name,
                errorMessage = uiState.errorMessage
            )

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
                        onLiveAnalysis = onLiveAnalysis,
                        onError = onCaptureError
                    )

                    LiveLensOverlay(
                        aimerMode = uiState.aimerMode,
                        liveReadQuality = uiState.liveReadQuality,
                        liveAimerRect = uiState.liveAimerRect,
                        liveDetectedBoxes = uiState.liveDetectedBoxes,
                        onUpdateLiveAimer = onUpdateLiveAimer
                    )

                    // Floating Google Lens-style controls at top of preview
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp, start = 8.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = uiState.aimerMode == AimerMode.MANUAL_FRAME,
                            onClick = { onAimerModeChange(AimerMode.MANUAL_FRAME) },
                            leadingIcon = {
                                Icon(Icons.Default.CropFree, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Aimer") },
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
                            label = { Text("Auto") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                labelColor = Color.White,
                                iconColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = uiState.autoCaptureEnabled,
                            onClick = { onAutoCaptureChange(!uiState.autoCaptureEnabled) },
                            label = { Text(if (uiState.autoCaptureEnabled) "AutoCap ON" else "Manual") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.Black.copy(alpha = 0.55f),
                                labelColor = Color.White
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

    if (showTemplateDialog) {
        TemplateSelectorDialog(
            templates = uiState.templates,
            selected = uiState.selectedTemplate,
            onSelect = {
                onSelectTemplate(it)
                showTemplateDialog = false
            },
            onAddNew = {
                showTemplateDialog = false
                showAddTemplateDialog = true
            },
            onDismiss = { showTemplateDialog = false }
        )
    }

    if (showAddTemplateDialog) {
        AddTemplateDialog(
            onSave = { newTemplate ->
                onSaveCustomTemplate(newTemplate)
                showAddTemplateDialog = false
            },
            onDismiss = { showAddTemplateDialog = false }
        )
    }
}

@Composable
private fun LiveLensOverlay(
    aimerMode: AimerMode,
    liveReadQuality: LiveReadQuality,
    liveAimerRect: NormalizedCropRect,
    liveDetectedBoxes: List<NormalizedCropRect>,
    onUpdateLiveAimer: (NormalizedCropRect) -> Unit
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val latestRect by rememberUpdatedState(liveAimerRect)
    val latestCallback by rememberUpdatedState(onUpdateLiveAimer)

    val frameColor = if (liveReadQuality == LiveReadQuality.GOOD) {
        Color(0xFF00E676) // Green = Good / Readable
    } else {
        Color(0xFFFF5252) // Red = Bad / Align label
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
    ) {
        if (aimerMode == AimerMode.MANUAL_FRAME && boxSize.width > 0 && boxSize.height > 0) {
            var activeHandle by remember { mutableStateOf<DragHandle?>(null) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boxSize) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val nx = startOffset.x / boxSize.width
                                val ny = startOffset.y / boxSize.height
                                activeHandle = hitTestHandle(nx, ny, latestRect, threshold = 0.14f)
                            },
                            onDragEnd = { activeHandle = null },
                            onDragCancel = { activeHandle = null },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val handle = activeHandle ?: return@detectDragGestures
                                val dx = dragAmount.x / boxSize.width
                                val dy = dragAmount.y / boxSize.height
                                val updated = applyHandleDrag(latestRect, handle, dx, dy)
                                latestCallback(updated)
                            }
                        )
                    }
            ) {
                val leftPx = liveAimerRect.left * size.width
                val topPx = liveAimerRect.top * size.height
                val rightPx = liveAimerRect.right * size.width
                val bottomPx = liveAimerRect.bottom * size.height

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
                    color = frameColor,
                    drawHandles = true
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
                        color = frameColor,
                        drawHandles = false
                    )
                }
            }
        }
    }
}

private fun hitTestHandle(
    nx: Float,
    ny: Float,
    r: NormalizedCropRect,
    threshold: Float
): DragHandle? {
    val nearL = abs(nx - r.left) <= threshold
    val nearR = abs(nx - r.right) <= threshold
    val nearT = abs(ny - r.top) <= threshold
    val nearB = abs(ny - r.bottom) <= threshold
    val insideX = nx in (r.left - threshold)..(r.right + threshold)
    val insideY = ny in (r.top - threshold)..(r.bottom + threshold)

    return when {
        nearL && nearT -> DragHandle.TOP_LEFT
        nearR && nearT -> DragHandle.TOP_RIGHT
        nearL && nearB -> DragHandle.BOTTOM_LEFT
        nearR && nearB -> DragHandle.BOTTOM_RIGHT
        nearL && insideY -> DragHandle.LEFT
        nearR && insideY -> DragHandle.RIGHT
        nearT && insideX -> DragHandle.TOP
        nearB && insideX -> DragHandle.BOTTOM
        nx in r.left..r.right && ny in r.top..r.bottom -> DragHandle.MOVE
        else -> null
    }
}

private fun applyHandleDrag(
    r: NormalizedCropRect,
    handle: DragHandle,
    dx: Float,
    dy: Float
): NormalizedCropRect {
    return when (handle) {
        DragHandle.TOP_LEFT -> r.copy(left = r.left + dx, top = r.top + dy)
        DragHandle.TOP_RIGHT -> r.copy(right = r.right + dx, top = r.top + dy)
        DragHandle.BOTTOM_LEFT -> r.copy(left = r.left + dx, bottom = r.bottom + dy)
        DragHandle.BOTTOM_RIGHT -> r.copy(right = r.right + dx, bottom = r.bottom + dy)
        DragHandle.LEFT -> r.copy(left = r.left + dx)
        DragHandle.RIGHT -> r.copy(right = r.right + dx)
        DragHandle.TOP -> r.copy(top = r.top + dy)
        DragHandle.BOTTOM -> r.copy(bottom = r.bottom + dy)
        DragHandle.MOVE -> {
            val w = r.right - r.left
            val h = r.bottom - r.top
            val newL = (r.left + dx).coerceIn(0f, 1f - w)
            val newT = (r.top + dy).coerceIn(0f, 1f - h)
            NormalizedCropRect(newL, newT, newL + w, newT + h)
        }
    }.clamped()
}

private fun DrawScope.drawLensCorners(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    color: Color,
    drawHandles: Boolean
) {
    val cornerLen = minOf(right - left, bottom - top) * 0.18f
    val stroke = Stroke(width = 7f, cap = StrokeCap.Round)
    val path = Path().apply {
        moveTo(left, top + cornerLen)
        lineTo(left, top)
        lineTo(left + cornerLen, top)

        moveTo(right - cornerLen, top)
        lineTo(right, top)
        lineTo(right, top + cornerLen)

        moveTo(right, bottom - cornerLen)
        lineTo(right, bottom)
        lineTo(right - cornerLen, bottom)

        moveTo(left + cornerLen, bottom)
        lineTo(left, bottom)
        lineTo(left, bottom - cornerLen)
    }
    drawPath(path = path, color = color, style = stroke)

    if (drawHandles) {
        val r = 13f
        drawCircle(color, radius = r, center = Offset(left, top))
        drawCircle(color, radius = r, center = Offset(right, top))
        drawCircle(color, radius = r, center = Offset(left, bottom))
        drawCircle(color, radius = r, center = Offset(right, bottom))
    }
}

@Composable
private fun StatusBanner(
    status: ScanStatus,
    liveReadQuality: LiveReadQuality,
    autoCaptureEnabled: Boolean,
    selectedTemplateName: String,
    errorMessage: String?
) {
    val (bg, text) = when {
        errorMessage != null -> MaterialTheme.colorScheme.errorContainer to errorMessage
        status == ScanStatus.IDLE && liveReadQuality == LiveReadQuality.GOOD -> Color(0xFFE8F5E9) to
            if (autoCaptureEnabled) {
                "GOOD — Hold steady, auto-capturing... ($selectedTemplateName)"
            } else {
                "GOOD — Label readable, tap Capture ($selectedTemplateName)"
            }
        status == ScanStatus.IDLE -> Color(0xFFFFEBEE) to
            "BAD — Align label clearly inside frame ($selectedTemplateName)"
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
    onLiveAnalysis: (LiveAnalysisResult) -> Unit,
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
                    onLiveAnalysis = onLiveAnalysis,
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
    val latestRegions by rememberUpdatedState(cropRegions)
    val latestCallback by rememberUpdatedState(onUpdateRegion)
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
            var activeTarget by remember { mutableStateOf<Pair<Int, DragHandle>?>(null) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(boxSize) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val nx = start.x / boxSize.width
                                val ny = start.y / boxSize.height
                                for (idx in latestRegions.indices.reversed()) {
                                    val handle = hitTestHandle(nx, ny, latestRegions[idx], threshold = 0.14f)
                                    if (handle != null) {
                                        activeTarget = idx to handle
                                        break
                                    }
                                }
                            },
                            onDragEnd = { activeTarget = null },
                            onDragCancel = { activeTarget = null },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val (idx, handle) = activeTarget ?: return@detectDragGestures
                                val rect = latestRegions.getOrNull(idx) ?: return@detectDragGestures
                                val dx = dragAmount.x / boxSize.width
                                val dy = dragAmount.y / boxSize.height
                                latestCallback(idx, applyHandleDrag(rect, handle, dx, dy))
                            }
                        )
                    }
            ) {
                cropRegions.forEachIndexed { idx, rect ->
                    val color = palette[idx % palette.size]
                    val leftPx = rect.left * size.width
                    val topPx = rect.top * size.height
                    val rightPx = rect.right * size.width
                    val bottomPx = rect.bottom * size.height
                    drawRect(
                        color = color,
                        topLeft = Offset(leftPx, topPx),
                        size = Size(rightPx - leftPx, bottomPx - topPx),
                        style = Stroke(width = 5f)
                    )
                    drawCircle(color, radius = 12f, center = Offset(leftPx, topPx))
                    drawCircle(color, radius = 12f, center = Offset(rightPx, bottomPx))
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

@Composable
private fun TemplateSelectorDialog(
    templates: List<LabelTemplate>,
    selected: LabelTemplate,
    onSelect: (LabelTemplate) -> Unit,
    onAddNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Label Templates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                templates.forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(t) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Mfg: ${t.manufacturerKeywords}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (t.id == selected.id) {
                            Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    HorizontalDivider()
                }
                TextButton(onClick = onAddNew) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add New Template")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun AddTemplateDialog(
    onSave: (LabelTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mfgKeys by remember { mutableStateOf("Mkd. By,Mfd. By,Manufacturer") }
    var skipWords by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Label Template") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name (e.g. Bosch Parts)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mfgKeys,
                    onValueChange = { mfgKeys = it },
                    label = { Text("Manufacturer Keywords (comma-sep)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = skipWords,
                    onValueChange = { skipWords = it },
                    label = { Text("Logo Words to Skip in Part Name") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        LabelTemplate(
                            id = "custom_${System.currentTimeMillis()}",
                            name = name.trim(),
                            manufacturerKeywords = mfgKeys,
                            brandLogoSkipWords = skipWords,
                            isCustom = true
                        )
                    )
                }
            ) {
                Text("Save Template")
            }
        }
    )
}
