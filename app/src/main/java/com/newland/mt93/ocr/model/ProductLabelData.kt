package com.newland.mt93.ocr.model

enum class ProcessType(val label: String) {
    IN("IN"),
    OUT("OUT");

    companion object {
        fun fromString(value: String): ProcessType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IN
    }
}

/**
 * Represents the structured product information extracted from a single label.
 * All fields default to empty strings when not confidently matched; uncertain OCR
 * characters are preserved as-is in [rawOcrText] for manual verification.
 */
data class ProductLabelData(
    val labelIndex: Int = 0,
    val processType: ProcessType = ProcessType.IN,
    val productCode: String = "",
    val quantity: String = "",
    val productDescription: String = "",
    val mrp: String = "",
    val packingDate: String = "",
    val manufacturer: String = "",
    val rawOcrText: String = ""
)
