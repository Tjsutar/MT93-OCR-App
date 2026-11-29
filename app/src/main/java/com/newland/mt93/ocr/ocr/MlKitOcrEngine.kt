package com.newland.mt93.ocr.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.newland.mt93.ocr.model.OcrBlock
import com.newland.mt93.ocr.model.OcrBoundingBox
import com.newland.mt93.ocr.model.OcrDocument
import com.newland.mt93.ocr.model.OcrLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.Closeable

class OcrException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * On-device Google ML Kit Text Recognition (Latin) wrapper.
 * Preserves block and line hierarchy and runs off the main thread.
 */
class MlKitOcrEngine : Closeable {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(bitmap: Bitmap): OcrDocument = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val result: Text = try {
            recognizer.process(inputImage).await()
        } catch (t: Throwable) {
            throw OcrException("ML Kit text recognition failed: ${t.message}", t)
        }

        val blocks = result.textBlocks.map { block ->
            OcrBlock(
                text = block.text,
                lines = block.lines.map { line ->
                    OcrLine(
                        text = line.text,
                        boundingBox = line.boundingBox?.let {
                            OcrBoundingBox(it.left, it.top, it.right, it.bottom)
                        }
                    )
                },
                boundingBox = block.boundingBox?.let {
                    OcrBoundingBox(it.left, it.top, it.right, it.bottom)
                }
            )
        }

        if (result.text.isBlank() && blocks.isEmpty()) {
            throw OcrException("No printed text could be recognized in the selected region.")
        }

        OcrDocument(
            fullText = result.text,
            blocks = blocks
        )
    }

    override fun close() {
        recognizer.close()
    }
}
