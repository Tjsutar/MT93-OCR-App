package com.newland.mt93.ocr.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newland.mt93.ocr.camera.LiveAnalysisResult
import com.newland.mt93.ocr.camera.NormalizedCropRect
import com.newland.mt93.ocr.data.AppDatabase
import com.newland.mt93.ocr.data.ScannedRecord
import com.newland.mt93.ocr.data.ScannedRecordRepository
import com.newland.mt93.ocr.extraction.LabelFieldExtractor
import com.newland.mt93.ocr.model.LabelTemplate
import com.newland.mt93.ocr.model.OcrDocument
import com.newland.mt93.ocr.model.ProcessType
import com.newland.mt93.ocr.model.ProductLabelData
import com.newland.mt93.ocr.model.ScanStatus
import com.newland.mt93.ocr.model.TemplateRepository
import com.newland.mt93.ocr.ocr.MlKitOcrEngine
import com.newland.mt93.ocr.ocr.MultiLabelDetector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AimerMode {
    AUTO_DETECT,
    MANUAL_FRAME
}

enum class LiveReadQuality {
    BAD,
    GOOD
}

data class ReviewLabelItem(
    val data: ProductLabelData,
    val previewBitmap: Bitmap? = null
)

data class ScanUiState(
    val status: ScanStatus = ScanStatus.IDLE,
    val processType: ProcessType = ProcessType.IN,
    val aimerMode: AimerMode = AimerMode.MANUAL_FRAME,
    val autoCaptureEnabled: Boolean = true,
    val liveReadQuality: LiveReadQuality = LiveReadQuality.BAD,
    val stableGoodFrames: Int = 0,
    val liveAimerRect: NormalizedCropRect = NormalizedCropRect.DEFAULT_LABEL,
    val liveDetectedBoxes: List<NormalizedCropRect> = emptyList(),
    val templates: List<LabelTemplate> = TemplateRepository.builtInTemplates,
    val selectedTemplate: LabelTemplate = TemplateRepository.builtInTemplates.first(),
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

    private val _autoCaptureTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoCaptureTrigger: SharedFlow<Unit> = _autoCaptureTrigger.asSharedFlow()

    private val _uiState = MutableStateFlow(loadInitialState(application))
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    val savedRecords: StateFlow<List<ScannedRecord>> = repository.observeRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun loadInitialState(app: Application): ScanUiState {
        val all = TemplateRepository.loadAllTemplates(app)
        val selectedId = TemplateRepository.getSelectedTemplateId(app)
        val selected = all.firstOrNull { it.id == selectedId } ?: all.first()
        return ScanUiState(templates = all, selectedTemplate = selected)
    }

    fun selectTemplate(template: LabelTemplate) {
        TemplateRepository.setSelectedTemplateId(getApplication(), template.id)
        _uiState.update { it.copy(selectedTemplate = template) }
    }

    fun saveCustomTemplate(template: LabelTemplate) {
        val updated = TemplateRepository.saveCustomTemplate(getApplication(), template)
        TemplateRepository.setSelectedTemplateId(getApplication(), template.id)
        _uiState.update { it.copy(templates = updated, selectedTemplate = template) }
    }

    fun setProcessType(type: ProcessType) {
        _uiState.update { it.copy(processType = type) }
    }

    fun setAimerMode(mode: AimerMode) {
        _uiState.update { it.copy(aimerMode = mode, stableGoodFrames = 0, liveReadQuality = LiveReadQuality.BAD) }
    }

    fun setAutoCaptureEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoCaptureEnabled = enabled, stableGoodFrames = 0) }
    }

    fun updateLiveAimerRect(rect: NormalizedCropRect) {
        _uiState.update { it.copy(liveAimerRect = rect.clamped(), stableGoodFrames = 0) }
    }

    fun onLiveAnalysis(result: LiveAnalysisResult) {
        val state = _uiState.value
        if (state.status != ScanStatus.IDLE) return

        val docToCheck = if (state.aimerMode == AimerMode.MANUAL_FRAME &&
            result.imageWidth > 0 && result.imageHeight > 0
        ) {
            val aimer = state.liveAimerRect
            val filteredBlocks = result.document.blocks.filter { block ->
                val box = block.boundingBox ?: return@filter false
                val cx = box.centerX.toFloat() / result.imageWidth
                val cy = box.centerY.toFloat() / result.imageHeight
                cx in aimer.left..aimer.right && cy in aimer.top..aimer.bottom
            }
            OcrDocument(
                fullText = filteredBlocks.joinToString("\n") { it.text },
                blocks = filteredBlocks
            )
        } else {
            result.document
        }

        val extractor = LabelFieldExtractor(state.selectedTemplate.toExtractionConfig())
        val extracted = extractor.extract(docToCheck)
        val isGood = extracted.productCode.isNotBlank() &&
            (extracted.mrp.isNotBlank() || extracted.productDescription.isNotBlank())

        val nextCount = if (isGood) state.stableGoodFrames + 1 else 0
        val nextQuality = if (isGood) LiveReadQuality.GOOD else LiveReadQuality.BAD

        _uiState.update {
            it.copy(
                liveDetectedBoxes = result.detectedBoxes,
                liveReadQuality = nextQuality,
                stableGoodFrames = nextCount
            )
        }

        if (state.autoCaptureEnabled && nextCount >= 2) {
            _autoCaptureTrigger.tryEmit(Unit)
        }
    }

    fun setCapturing() {
        _uiState.update {
            it.copy(status = ScanStatus.CAPTURING, stableGoodFrames = 0, errorMessage = null)
        }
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
                stableGoodFrames = 0,
                errorMessage = null
            )
        }
    }

    fun onCaptureError(message: String) {
        _uiState.update {
            it.copy(status = ScanStatus.ERROR, stableGoodFrames = 0, errorMessage = message)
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
        val extractor = LabelFieldExtractor(state.selectedTemplate.toExtractionConfig())

        _uiState.update { it.copy(status = ScanStatus.PROCESSING_OCR, errorMessage = null) }

        viewModelScope.launch {
            try {
                val crops = multiLabelDetector.recognizeLabels(bitmap, manualRegions)
                val items = crops.mapIndexed { idx, crop ->
                    ReviewLabelItem(
                        data = extractor.extract(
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
                autoCaptureEnabled = state.autoCaptureEnabled,
                liveAimerRect = state.liveAimerRect,
                templates = state.templates,
                selectedTemplate = state.selectedTemplate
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
