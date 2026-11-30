package com.newland.mt93.ocr.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newland.mt93.ocr.camera.NormalizedCropRect
import com.newland.mt93.ocr.data.AppDatabase
import com.newland.mt93.ocr.data.ScannedRecord
import com.newland.mt93.ocr.data.ScannedRecordRepository
import com.newland.mt93.ocr.extraction.LabelFieldExtractor
import com.newland.mt93.ocr.model.ProcessType
import com.newland.mt93.ocr.model.ProductLabelData
import com.newland.mt93.ocr.model.ScanStatus
import com.newland.mt93.ocr.ocr.MlKitOcrEngine
import com.newland.mt93.ocr.ocr.MultiLabelDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AimerMode {
    AUTO_DETECT,
    MANUAL_FRAME
}

data class ReviewLabelItem(
    val data: ProductLabelData,
    val previewBitmap: Bitmap? = null
)

data class ScanUiState(
    val status: ScanStatus = ScanStatus.IDLE,
    val processType: ProcessType = ProcessType.IN,
    val aimerMode: AimerMode = AimerMode.MANUAL_FRAME,
    val liveAimerRect: NormalizedCropRect = NormalizedCropRect.DEFAULT_LABEL,
    val liveDetectedBoxes: List<NormalizedCropRect> = emptyList(),
    val capturedBitmap: Bitmap? = null,
    val cropRegions: List<NormalizedCropRect> = emptyList(),
    val reviewItems: List<ReviewLabelItem> = emptyList(),
    val activeLabelIndex: Int = 0,
    val errorMessage: String? = null,
    val saveSuccessMessage: String? = null
)

class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScannedRecordRepository(
        AppDatabase.getInstance(application).scannedRecordDao()
    )
    private val ocrEngine = MlKitOcrEngine()
    private val multiLabelDetector = MultiLabelDetector(ocrEngine)
    private val fieldExtractor = LabelFieldExtractor()

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    val savedRecords: StateFlow<List<ScannedRecord>> = repository.observeRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setProcessType(type: ProcessType) {
        _uiState.update { it.copy(processType = type) }
    }

    fun setAimerMode(mode: AimerMode) {
        _uiState.update { it.copy(aimerMode = mode) }
    }

    fun updateLiveAimerRect(rect: NormalizedCropRect) {
        _uiState.update { it.copy(liveAimerRect = rect.clamped()) }
    }

    fun onLiveBoxesDetected(boxes: List<NormalizedCropRect>) {
        if (_uiState.value.status == ScanStatus.IDLE) {
            _uiState.update { it.copy(liveDetectedBoxes = boxes) }
        }
    }

    fun setCapturing() {
        _uiState.update { it.copy(status = ScanStatus.CAPTURING, errorMessage = null) }
    }

    fun onPhotoCaptured(bitmap: Bitmap) {
        _uiState.value.capturedBitmap?.let { previous ->
            if (previous !== bitmap && !previous.isRecycled) previous.recycle()
        }
        recycleReviewPreviews()
        val initialCrops = when (_uiState.value.aimerMode) {
            AimerMode.MANUAL_FRAME -> listOf(_uiState.value.liveAimerRect)
            AimerMode.AUTO_DETECT -> emptyList()
        }
        _uiState.update {
            it.copy(
                status = ScanStatus.CROPPING,
                capturedBitmap = bitmap,
                cropRegions = initialCrops,
                reviewItems = emptyList(),
                activeLabelIndex = 0,
                errorMessage = null
            )
        }
    }

    fun onCaptureError(message: String) {
        _uiState.update {
            it.copy(status = ScanStatus.ERROR, errorMessage = message)
        }
    }

    fun addCropRegion() {
        _uiState.update { state ->
            val offset = (state.cropRegions.size * 0.05f).coerceAtMost(0.25f)
            val next = NormalizedCropRect(
                left = 0.08f + offset,
                top = 0.15f + offset,
                right = (0.92f - (0.20f - offset)).coerceAtLeast(0.45f),
                bottom = (0.65f + offset).coerceAtMost(0.95f)
            ).clamped()
            state.copy(cropRegions = state.cropRegions + next)
        }
    }

    fun updateCropRegion(index: Int, rect: NormalizedCropRect) {
        _uiState.update { state ->
            if (index !in state.cropRegions.indices) return@update state
            val updated = state.cropRegions.toMutableList()
            updated[index] = rect.clamped()
            state.copy(cropRegions = updated)
        }
    }

    fun removeCropRegion(index: Int) {
        _uiState.update { state ->
            if (index !in state.cropRegions.indices) return@update state
            val updated = state.cropRegions.toMutableList().apply { removeAt(index) }
            state.copy(cropRegions = updated)
        }
    }

    fun processCapturedImage(onReadyForReview: () -> Unit) {
        val state = _uiState.value
        val bitmap = state.capturedBitmap ?: return
        val manualRegions = state.cropRegions
        val currentProcess = state.processType

        _uiState.update { it.copy(status = ScanStatus.PROCESSING_OCR, errorMessage = null) }

        viewModelScope.launch {
            try {
                val crops = multiLabelDetector.recognizeLabels(bitmap, manualRegions)
                val items = crops.mapIndexed { idx, crop ->
                    ReviewLabelItem(
                        data = fieldExtractor.extract(
                            document = crop.document,
                            labelIndex = idx,
                            processType = currentProcess
                        ),
                        previewBitmap = crop.previewBitmap
                    )
                }
                _uiState.update {
                    it.copy(
                        status = ScanStatus.READY_FOR_REVIEW,
                        reviewItems = items,
                        activeLabelIndex = 0,
                        errorMessage = null
                    )
                }
                onReadyForReview()
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        status = ScanStatus.ERROR,
                        errorMessage = t.message ?: "OCR processing failed."
                    )
                }
            }
        }
    }

    fun retake() {
        _uiState.value.capturedBitmap?.let { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        recycleReviewPreviews()
        _uiState.update { state ->
            ScanUiState(
                status = ScanStatus.IDLE,
                processType = state.processType,
                aimerMode = state.aimerMode,
                liveAimerRect = state.liveAimerRect
            )
        }
    }

    fun selectLabelIndex(index: Int) {
        _uiState.update { state ->
            if (index in state.reviewItems.indices) {
                state.copy(activeLabelIndex = index)
            } else {
                state
            }
        }
    }

    fun updateActiveLabel(transform: (ProductLabelData) -> ProductLabelData) {
        _uiState.update { state ->
            val idx = state.activeLabelIndex
            if (idx !in state.reviewItems.indices) return@update state
            val updated = state.reviewItems.toMutableList()
            val item = updated[idx]
            updated[idx] = item.copy(data = transform(item.data))
            state.copy(reviewItems = updated)
        }
    }

    fun discardActiveLabel(onNoLabelsLeft: () -> Unit) {
        val state = _uiState.value
        val idx = state.activeLabelIndex
        if (idx !in state.reviewItems.indices) return

        val removed = state.reviewItems[idx]
        removed.previewBitmap?.let { if (!it.isRecycled) it.recycle() }

        val remaining = state.reviewItems.toMutableList().apply { removeAt(idx) }
        val nextIdx = idx.coerceAtMost((remaining.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(reviewItems = remaining, activeLabelIndex = nextIdx)
        }
        if (remaining.isEmpty()) {
            onNoLabelsLeft()
        }
    }

    fun saveActiveLabel(onSaved: (remainingCount: Int) -> Unit) {
        val state = _uiState.value
        val idx = state.activeLabelIndex
        val current = state.reviewItems.getOrNull(idx) ?: return

        viewModelScope.launch {
            repository.saveRecord(ScannedRecord.fromLabelData(current.data))
            current.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
            val remaining = state.reviewItems.toMutableList().apply { removeAt(idx) }
            val nextIdx = idx.coerceAtMost((remaining.size - 1).coerceAtLeast(0))
            _uiState.update {
                it.copy(
                    reviewItems = remaining,
                    activeLabelIndex = nextIdx,
                    saveSuccessMessage = "Saved ${current.data.productCode.ifBlank { "record" }}"
                )
            }
            onSaved(remaining.size)
        }
    }

    fun saveAllLabels(onSavedAll: () -> Unit) {
        val items = _uiState.value.reviewItems
        if (items.isEmpty()) return

        viewModelScope.launch {
            repository.saveAll(items.map { ScannedRecord.fromLabelData(it.data) })
            recycleReviewPreviews()
            _uiState.update {
                it.copy(
                    reviewItems = emptyList(),
                    activeLabelIndex = 0,
                    saveSuccessMessage = "Saved ${items.size} record(s)"
                )
            }
            onSavedAll()
        }
    }

    fun deleteRecord(id: Long) {
        viewModelScope.launch {
            repository.deleteRecord(id)
        }
    }

    private fun recycleReviewPreviews() {
        _uiState.value.reviewItems.forEach { item ->
            item.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    override fun onCleared() {
        super.onCleared()
        _uiState.value.capturedBitmap?.let { if (!it.isRecycled) it.recycle() }
        recycleReviewPreviews()
        ocrEngine.close()
    }
}
