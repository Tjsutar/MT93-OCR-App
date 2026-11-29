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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scanner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.asImageBitmap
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
import com.newland.mt93.ocr.model.ScanStatus
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    uiState: ScanUiState,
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
                        onError = onCaptureError
                    )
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
                cropCount = uiState.cropRegions.size,
                isBusy = uiState.status == ScanStatus.CAPTURING ||
                    uiState.status == ScanStatus.PROCESSING_OCR,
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
private fun StatusBanner(status: ScanStatus, errorMessage: String?) {
    val (bg, text) = when {
        errorMessage != null -> MaterialTheme.colorScheme.errorContainer to errorMessage
        status == ScanStatus.IDLE -> MaterialTheme.colorScheme.primaryContainer to
            "Ready — Point rear camera at label(s) and tap Capture"
        status == ScanStatus.CAPTURING -> MaterialTheme.colorScheme.secondaryContainer to
            "Capturing high-clarity image..."
        status == ScanStatus.CROPPING -> MaterialTheme.colorScheme.primaryContainer to
            "Optional: Add crop box(es) for specific labels, or tap Scan Labels"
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
                cameraController.bindToPreview(lifecycleOwner, this) { err ->
                    onError("Camera init error: ${err.message}")
                }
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

@Composable
private fun BottomScanControls(
    hasCapturedImage: Boolean,
    cropCount: Int,
    isBusy: Boolean,
    onCapture: () -> Unit,
    onRetake: () -> Unit,
    onAddCrop: () -> Unit,
    onRemoveLastCrop: () -> Unit,
    onScan: () -> Unit
) {
    Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        if (!hasCapturedImage) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onCapture,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Capture Label(s)")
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
