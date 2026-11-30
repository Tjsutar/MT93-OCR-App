package com.newland.mt93.ocr.ocr

import android.graphics.Bitmap
import com.newland.mt93.ocr.camera.ImageCropper
import com.newland.mt93.ocr.camera.NormalizedCropRect
import com.newland.mt93.ocr.model.OcrBlock
import com.newland.mt93.ocr.model.OcrBoundingBox
import com.newland.mt93.ocr.model.OcrDocument
import kotlin.math.max
import kotlin.math.min

data class RecognizedLabelCrop(
    val document: OcrDocument,
    val previewBitmap: Bitmap?
)

/**
 * Isolates multiple product labels from a single photograph and runs OCR
 * independently on each cropped label region to prevent cross-label field mixing.
 */
class MultiLabelDetector(private val ocrEngine: MlKitOcrEngine) {

    /**
     * If [manualRegions] is non-empty, each region is cropped and recognized independently.
     * Otherwise, runs a layout pass on [fullBitmap], clusters spatially separated label
     * blocks, crops each label independently, and re-runs OCR on each crop.
     */
    suspend fun recognizeLabels(
        fullBitmap: Bitmap,
        manualRegions: List<NormalizedCropRect> = emptyList()
    ): List<RecognizedLabelCrop> {
        if (manualRegions.isNotEmpty()) {
            return manualRegions.map { region ->
                val cropped = ImageCropper.cropNormalized(fullBitmap, region)
                val ocrReady = ImageCropper.resizeForOcr(cropped, maxDimension = 1600)
                val doc = ocrEngine.recognize(ocrReady)
                val thumb = createPreviewThumbnail(ocrReady)
                if (ocrReady !== thumb && !ocrReady.isRecycled) ocrReady.recycle()
                RecognizedLabelCrop(doc, thumb)
            }
        }

        val initialDoc = ocrEngine.recognize(fullBitmap)
        val clusters = clusterLabelRegions(initialDoc.blocks, fullBitmap.width, fullBitmap.height)
        if (clusters.size <= 1) {
            return listOf(RecognizedLabelCrop(initialDoc, createPreviewThumbnail(fullBitmap)))
        }

        return clusters.mapNotNull { box ->
            val cropped = ImageCropper.cropPixelBox(fullBitmap, box, paddingPx = 28)
            try {
                val doc = ocrEngine.recognize(cropped)
                val thumb = createPreviewThumbnail(cropped)
                RecognizedLabelCrop(doc, thumb)
            } catch (_: OcrException) {
                null
            } finally {
                if (!cropped.isRecycled) cropped.recycle()
            }
        }.ifEmpty {
            listOf(RecognizedLabelCrop(initialDoc, createPreviewThumbnail(fullBitmap)))
        }
    }

    private fun createPreviewThumbnail(source: Bitmap): Bitmap? {
        if (source.isRecycled) return null
        val longest = max(source.width, source.height)
        if (longest <= 720) {
            return source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        }
        val scale = 720f / longest.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    companion object {
        /**
         * Groups OCR blocks into separate label bounding boxes when significant horizontal
         * or vertical whitespace separates distinct labels in the same photo.
         */
        fun clusterLabelRegions(
            blocks: List<OcrBlock>,
            imageWidth: Int,
            imageHeight: Int
        ): List<OcrBoundingBox> {
            val boxes = blocks.mapNotNull { it.boundingBox }
            if (boxes.size <= 1) return boxes

            val horizontalGapThreshold = (imageWidth * 0.08f).toInt().coerceAtLeast(32)
            val verticalGapThreshold = (imageHeight * 0.10f).toInt().coerceAtLeast(40)

            val visited = BooleanArray(boxes.size)
            val clusters = mutableListOf<OcrBoundingBox>()

            for (i in boxes.indices) {
                if (visited[i]) continue
                visited[i] = true
                val queue = ArrayDeque<Int>()
                queue.add(i)

                var minL = boxes[i].left
                var minT = boxes[i].top
                var maxR = boxes[i].right
                var maxB = boxes[i].bottom

                while (queue.isNotEmpty()) {
                    val curr = boxes[queue.removeFirst()]
                    for (j in boxes.indices) {
                        if (visited[j]) continue
                        if (areSameLabelCluster(curr, boxes[j], horizontalGapThreshold, verticalGapThreshold)) {
                            visited[j] = true
                            queue.add(j)
                            minL = min(minL, boxes[j].left)
                            minT = min(minT, boxes[j].top)
                            maxR = max(maxR, boxes[j].right)
                            maxB = max(maxB, boxes[j].bottom)
                        }
                    }
                }
                clusters.add(OcrBoundingBox(minL, minT, maxR, maxB))
            }

            // Order top-to-bottom, then left-to-right
            return clusters.sortedWith(compareBy({ it.top / 100 }, { it.left }))
        }

        private fun areSameLabelCluster(
            a: OcrBoundingBox,
            b: OcrBoundingBox,
            hGap: Int,
            vGap: Int
        ): Boolean {
            val horizontalDist = max(0, max(a.left - b.right, b.left - a.right))
            val verticalDist = max(0, max(a.top - b.bottom, b.top - a.bottom))
            return horizontalDist <= hGap && verticalDist <= vGap
        }
    }
}
