package com.newland.mt93.ocr.extraction

import com.newland.mt93.ocr.model.ExtractionConfig
import com.newland.mt93.ocr.model.OcrDocument
import com.newland.mt93.ocr.model.ProcessType
import com.newland.mt93.ocr.model.ProductLabelData

/**
 * Dynamically extracts structured product fields from ML Kit OCR output using
 * configurable regular expressions and line-level contextual matching.
 *
 * Uncertain OCR characters (e.g., O/0, I/1, S/5) are never silently auto-corrected;
 * the unmodified [OcrDocument.fullText] is preserved in [ProductLabelData.rawOcrText].
 */
class LabelFieldExtractor(
    private val config: ExtractionConfig = ExtractionConfig()
) {

    fun extract(
        document: OcrDocument,
        labelIndex: Int = 0,
        processType: ProcessType = ProcessType.IN
    ): ProductLabelData {
        val lines = document.blocks
            .flatMap { it.lines }
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty {
                document.fullText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            }

        val claimedIndices = mutableSetOf<Int>()

        val mrp = extractMrp(lines, claimedIndices)
        val quantity = extractQuantity(lines, claimedIndices)
        val packingDate = extractPackingDate(lines, claimedIndices)
        val productCode = extractProductCode(lines, claimedIndices)
        val manufacturer = extractManufacturer(lines, claimedIndices)
        val description = extractDescription(
            lines = lines,
            claimed = claimedIndices,
            extractedCode = productCode,
            extractedQty = quantity
        )

        return ProductLabelData(
            labelIndex = labelIndex,
            processType = processType,
            productCode = productCode,
            quantity = quantity,
            productDescription = description,
            mrp = mrp,
            packingDate = packingDate,
            manufacturer = manufacturer,
            rawOcrText = document.fullText
        )
    }

    private fun extractMrp(lines: List<String>, claimed: MutableSet<Int>): String {
        for ((index, line) in lines.withIndex()) {
            val match = config.mrpRegex.find(line)
                ?: config.mrpLabelOnlyRegex.find(line)
            if (match != null) {
                claimed.add(index)
                return match.groupValues[1].trim()
            }
        }
        return ""
    }

    private fun extractQuantity(lines: List<String>, claimed: MutableSet<Int>): String {
        for ((index, line) in lines.withIndex()) {
            val match = config.quantityLabelRegex.find(line)
                ?: config.quantityStandaloneRegex.find(line)
            if (match != null) {
                // Only claim the line if it doesn't also hold an unclaimed product code (e.g., "1195WG 1 NOS")
                val remainder = line.replace(match.value, "").trim()
                if (remainder.isEmpty() || config.productCodeStandaloneRegex.find(remainder) == null) {
                    claimed.add(index)
                }
                return match.groupValues[1].trim().replace(Regex("""\s+"""), " ")
            }
        }

        // Handle quantity split across two adjacent lines (e.g., "1" followed by "NOS")
        for (index in 0 until lines.size - 1) {
            if (index in claimed || (index + 1) in claimed) continue
            val first = lines[index]
            val second = lines[index + 1]
            if (first.matches(Regex("""\d{1,5}""")) && config.quantityUnitOnlyRegex.matches(second)) {
                claimed.add(index)
                claimed.add(index + 1)
                return "$first ${second.uppercase()}"
            }
        }
        return ""
    }

    private fun extractPackingDate(lines: List<String>, claimed: MutableSet<Int>): String {
        var found = ""
        for ((index, line) in lines.withIndex()) {
            val labelMatch = config.packingDateLabelRegex.find(line)
            if (labelMatch != null) {
                claimed.add(index)
                if (found.isEmpty()) found = labelMatch.groupValues[1].trim()
            } else if (line.trim().uppercase().let {
                    it.startsWith("PKD") || it.startsWith("PKG") || it.startsWith("PACKING DATE")
                }
            ) {
                // Claim even garbled PKD lines (e.g. "PKD. ON.0CT /6") so Part Name never picks them
                claimed.add(index)
            }
        }
        if (found.isNotEmpty()) return found

        for ((index, line) in lines.withIndex()) {
            if (index in claimed || isNoiseLine(line)) continue
            val standalone = config.packingDateStandaloneRegex.find(line)
            if (standalone != null) {
                claimed.add(index)
                return standalone.groupValues[1].trim()
            }
        }
        return ""
    }

    private fun extractProductCode(lines: List<String>, claimed: MutableSet<Int>): String {
        // Pass 1: explicit label prefix (same line or next line, ignoring header words like "QTY.")
        for ((index, line) in lines.withIndex()) {
            val match = config.productCodeLabelRegex.find(line)
            if (match != null) {
                val candidate = match.groupValues[1].trim()
                if (!isReservedHeaderToken(candidate)) {
                    claimed.add(index)
                    return candidate
                }
                // Header line like "P.NO. QTY." -> check next line for actual code
                claimed.add(index)
                if (index + 1 < lines.size) {
                    val nextLine = lines[index + 1]
                    val nextToken = config.productCodeStandaloneRegex.find(nextLine)
                    if (nextToken != null && !isReservedHeaderToken(nextToken.value)) {
                        if (config.quantityStandaloneRegex.find(nextLine) == null) {
                            claimed.add(index + 1)
                        }
                        return nextToken.value.trim()
                    }
                }
                continue
            }

            if (isHeaderOnly(line, listOf("product number", "product no", "product code", "part no", "p.no", "p.no.")) &&
                index + 1 < lines.size
            ) {
                claimed.add(index)
                val nextLine = lines[index + 1]
                val nextToken = config.productCodeStandaloneRegex.find(nextLine)
                if (nextToken != null && !isReservedHeaderToken(nextToken.value)) {
                    claimed.add(index + 1)
                    return nextToken.value.trim()
                }
            }
        }

        // Pass 2: standalone alphanumeric product code on unclaimed lines
        for ((index, line) in lines.withIndex()) {
            if (index in claimed || isNoiseLine(line)) continue
            val candidate = config.productCodeStandaloneRegex.find(line)
            if (candidate != null &&
                !isReservedHeaderToken(candidate.value) &&
                !looksLikeDateOrUnit(candidate.value)
            ) {
                claimed.add(index)
                return candidate.value.trim()
            }
        }
        return ""
    }

    private fun extractManufacturer(lines: List<String>, claimed: MutableSet<Int>): String {
        // Pass 1: explicit manufacturer label (including "Mkd By :", "Mfd By :", etc.)
        for ((index, line) in lines.withIndex()) {
            val match = config.manufacturerLabelRegex.find(line)
            if (match != null) {
                val value = match.groupValues[1].trim()
                claimed.add(index)
                if (value.isNotEmpty()) return value
                if (index + 1 < lines.size && index + 1 !in claimed) {
                    claimed.add(index + 1)
                    return lines[index + 1].trim()
                }
            }
        }

        // Pass 2: line containing known manufacturer suffix keywords
        for ((index, line) in lines.withIndex()) {
            if (index in claimed || isNoiseLine(line)) continue
            val upper = line.uppercase()
            if (config.manufacturerSuffixKeywords.any { keyword -> upper.contains(keyword) }) {
                claimed.add(index)
                return line.trim()
            }
        }

        // Pass 3: bottom-most unclaimed multi-word alphabetic line (excluding noise/headers)
        for (index in lines.indices.reversed()) {
            if (index in claimed || isNoiseLine(lines[index])) continue
            val line = lines[index]
            if (line.split(Regex("""\s+""")).size >= 2 &&
                line.count { it.isLetter() } >= 4 &&
                !isReservedHeaderToken(line)
            ) {
                claimed.add(index)
                return line.trim()
            }
        }
        return ""
    }

    private fun extractDescription(
        lines: List<String>,
        claimed: MutableSet<Int>,
        extractedCode: String,
        extractedQty: String
    ): String {
        // Pass 1: explicit description label
        for ((index, line) in lines.withIndex()) {
            val match = config.descriptionLabelRegex.find(line)
            if (match != null) {
                val value = match.groupValues[1].trim()
                claimed.add(index)
                if (value.isNotEmpty()) return value
                if (index + 1 < lines.size && index + 1 !in claimed) {
                    claimed.add(index + 1)
                    return lines[index + 1].trim()
                }
            }
        }

        // Clean any shared line that still contains the extracted Product Code or Quantity
        val cleanedLines = lines.map { line ->
            stripCodeAndQty(line, extractedCode, extractedQty)
        }

        // Pass 2: prefer uppercase descriptive lines (Part Name on labels is typically uppercase)
        val uppercaseCandidates = cleanedLines.indices
            .filter {
                val cleaned = cleanedLines[it]
                it !in claimed &&
                    cleaned.isNotEmpty() &&
                    !isNoiseLine(cleaned) &&
                    !isReservedHeaderToken(cleaned) &&
                    !isBrandLogoOrAddressLine(cleaned)
            }
            .filter { idx ->
                val line = cleanedLines[idx]
                val letters = line.filter { it.isLetter() }
                letters.length >= 4 &&
                    letters.all { it.isUpperCase() } &&
                    (line.contains(" ") || line.contains("/") || line.length >= 8)
            }

        if (uppercaseCandidates.isNotEmpty()) {
            val firstIdx = uppercaseCandidates.first()
            claimed.add(firstIdx)
            val nextIdx = firstIdx + 1
            return if (nextIdx in uppercaseCandidates) {
                claimed.add(nextIdx)
                "${cleanedLines[firstIdx]} ${cleanedLines[nextIdx]}".trim()
            } else {
                cleanedLines[firstIdx].trim()
            }
        }

        // Pass 3: fallback to any unclaimed multi-word descriptive line
        val candidateIndex = cleanedLines.indices
            .filter {
                val cleaned = cleanedLines[it]
                it !in claimed &&
                    cleaned.isNotEmpty() &&
                    !isNoiseLine(cleaned) &&
                    !isReservedHeaderToken(cleaned) &&
                    !isBrandLogoOrAddressLine(cleaned)
            }
            .firstOrNull { idx ->
                val line = cleanedLines[idx]
                line.any { it.isLetter() } &&
                    (line.contains(" ") || line.contains("/")) &&
                    line.length >= 4
            }

        if (candidateIndex != null) {
            claimed.add(candidateIndex)
            return cleanedLines[candidateIndex].trim()
        }
        return ""
    }

    private fun stripCodeAndQty(line: String, code: String, qty: String): String {
        var result = line
        if (code.isNotBlank()) {
            result = result.replace(Regex("""\b${Regex.escape(code)}\b"""), " ")
        }
        if (qty.isNotBlank()) {
            result = result.replace(Regex("""(?i)\b${Regex.escape(qty).replace("\\ ", "\\s+")}\b"""), " ")
        }
        return result.replace(Regex("""\s+"""), " ").trim()
    }

    private fun isReservedHeaderToken(token: String): Boolean {
        val cleaned = token.uppercase().trim().trimEnd('.', ':')
        return cleaned in config.reservedHeaderTokens
    }

    private fun isHeaderOnly(line: String, headers: List<String>): Boolean {
        val normalized = line.lowercase().trimEnd(':', '-', ' ')
        return headers.any { normalized == it }
    }

    private fun looksLikeDateOrUnit(token: String): Boolean {
        return config.packingDateStandaloneRegex.matches(token) ||
            config.quantityStandaloneRegex.matches(token)
    }

    private fun isNoiseLine(line: String): Boolean {
        return config.ignoreNoiseLineRegex.matches(line)
    }

    private fun isBrandLogoOrAddressLine(line: String): Boolean {
        val upper = line.uppercase().trim()
        if (config.brandLogoSkipWords.any { upper == it || upper.contains(it) }) return true
        if (config.manufacturerSuffixKeywords.any { upper.contains(it) }) return true
        if (upper.startsWith("PKD") || upper.startsWith("PKG") ||
            upper.startsWith("M.R.P") || upper.startsWith("MRP") ||
            upper.startsWith("P.NO") || upper.startsWith("QTY") ||
            upper.contains("RS.")
        ) {
            return true
        }
        return false
    }
}
