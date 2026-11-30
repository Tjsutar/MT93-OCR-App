package com.newland.mt93.ocr.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.newland.mt93.ocr.model.OcrBlock
import com.newland.mt93.ocr.model.OcrBoundingBox
import com.newland.mt93.ocr.model.OcrDocument
import com.newland.mt93.ocr.model.OcrLine
import com.newland.mt93.ocr.ocr.MultiLabelDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class LiveAnalysisResult(
    val detectedBoxes: List<NormalizedCropRect>,
    val document: OcrDocument,
    val imageWidth: Int,
    val imageHeight: Int
)

/**
 * Manages CameraX lifecycle, rear camera binding, continuous/tap autofocus,
 * throttled live label detection (Google Lens-style), and high-clarity capture.
 */
class CameraController(private val context: Context) {

    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val captureExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val liveRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @Volatile
    private var lastAnalysisTimeMs: Long = 0L

    @SuppressLint("UnsafeOptInUsageError")
    fun bindToPreview(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        onLiveAnalysis: (LiveAnalysisResult) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val preview = Preview.Builder()
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                imageCapture = capture

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            val now = System.currentTimeMillis()
                            if (now - lastAnalysisTimeMs < 550L) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val mediaImage = imageProxy.image
                            if (mediaImage == null) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            lastAnalysisTimeMs = now
                            val rotation = imageProxy.imageInfo.rotationDegrees
                            val uprightW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                            val uprightH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

                            val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                            liveRecognizer.process(inputImage)
                                .addOnSuccessListener { result ->
                                    val blocks = result.textBlocks.map { b ->
                                        OcrBlock(
                                            text = b.text,
                                            lines = b.lines.map { l ->
                                                OcrLine(
                                                    text = l.text,
                                                    boundingBox = l.boundingBox?.let {
                                                        OcrBoundingBox(it.left, it.top, it.right, it.bottom)
                                                    }
                                                )
                                            },
                                            boundingBox = b.boundingBox?.let {
                                                OcrBoundingBox(it.left, it.top, it.right, it.bottom)
                                            }
                                        )
                                    }
                                    val clusters = MultiLabelDetector.clusterLabelRegions(blocks, uprightW, uprightH)
                                    val normalized = clusters.map { box ->
                                        NormalizedCropRect(
                                            left = (box.left.toFloat() / uprightW) - 0.02f,
                                            top = (box.top.toFloat() / uprightH) - 0.02f,
                                            right = (box.right.toFloat() / uprightW) + 0.02f,
                                            bottom = (box.bottom.toFloat() / uprightH) + 0.02f
                                        ).clamped()
                                    }
                                    onLiveAnalysis(
                                        LiveAnalysisResult(
                                            detectedBoxes = normalized,
                                            document = OcrDocument(result.text, blocks),
                                            imageWidth = uprightW,
                                            imageHeight = uprightH
                                        )
                                    )
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        }
                    }

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    capture,
                    analysis
                )
            } catch (t: Throwable) {
                onError(t)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Triggers autofocus at a tapped point on the preview.
     */
    fun focusAt(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    fun setTorchEnabled(enabled: Boolean) {
        val cam = camera ?: return
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(enabled)
        }
    }

    /**
     * Captures a photo to a temporary file, decodes & orients it off the main thread,
     * and cleans up the temporary file.
     */
    suspend fun captureBitmap(): Bitmap {
        val capture = imageCapture
            ?: throw IllegalStateException("Camera is not initialized yet.")

        val tempFile = File.createTempFile("mt93_scan_", ".jpg", context.cacheDir)
        try {
            captureToFile(capture, tempFile)
            return withContext(Dispatchers.IO) {
                ImageCropper.decodeAndOrient(tempFile, maxDimension = 2048)
            }
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun captureToFile(capture: ImageCapture, outputFile: File) {
        suspendCancellableCoroutine { cont ->
            val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
            capture.takePicture(
                outputOptions,
                captureExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                }
            )
        }
    }

    fun release() {
        cameraProvider?.unbindAll()
        liveRecognizer.close()
        captureExecutor.shutdown()
        analysisExecutor.shutdown()
    }
}
