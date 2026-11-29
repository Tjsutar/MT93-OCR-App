package com.newland.mt93.ocr.model

/**
 * Pure-Kotlin representation of OCR bounding box coordinates so OCR structure
 * and field extraction remain testable on the JVM without Android framework classes.
 */
data class OcrBoundingBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

data class OcrLine(
    val text: String,
    val boundingBox: OcrBoundingBox? = null
)

data class OcrBlock(
    val text: String,
    val lines: List<OcrLine>,
    val boundingBox: OcrBoundingBox? = null
)

data class OcrDocument(
    val fullText: String,
    val blocks: List<OcrBlock>
)

enum class ScanStatus {
    IDLE,
    CAPTURING,
    CROPPING,
    PROCESSING_OCR,
    READY_FOR_REVIEW,
    ERROR
}
