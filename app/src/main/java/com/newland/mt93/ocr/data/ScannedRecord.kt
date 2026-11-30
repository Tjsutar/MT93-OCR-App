package com.newland.mt93.ocr.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.newland.mt93.ocr.model.ProductLabelData

@Entity(tableName = "scanned_records")
data class ScannedRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val processType: String = "IN",
    val productCode: String,
    val quantity: String,
    val productDescription: String,
    val mrp: String,
    val packingDate: String,
    val manufacturer: String,
    val rawOcrText: String,
    val scannedAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        fun fromLabelData(data: ProductLabelData): ScannedRecord = ScannedRecord(
            processType = data.processType.name,
            productCode = data.productCode.trim(),
            quantity = data.quantity.trim(),
            productDescription = data.productDescription.trim(),
            mrp = data.mrp.trim(),
            packingDate = data.packingDate.trim(),
            manufacturer = data.manufacturer.trim(),
            rawOcrText = data.rawOcrText
        )
    }
}
