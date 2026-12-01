package com.newland.mt93.ocr.model

/**
 * Configurable regex and keyword rules for dynamic product label field extraction.
 * Adjust patterns here to support additional label layouts without altering parser logic.
 */
data class ExtractionConfig(
    val productCodeLabelRegex: Regex = Regex(
        """(?i)(?:product\s*(?:no\.?|number|code)|part\s*(?:no\.?|code)|item\s*(?:no\.?|code)|p\.?\s*no\.?|code)\s*[:\-]?\s*([A-Z0-9][A-Z0-9\-/]{2,19})"""
    ),
    val productCodeStandaloneRegex: Regex = Regex(
        """\b(?=[A-Z0-9\-/]*\d)(?=[A-Z0-9\-/]*[A-Z])[A-Z0-9][A-Z0-9\-/]{3,14}\b"""
    ),
    val reservedHeaderTokens: Set<String> = setOf(
        "QTY", "QUANTITY", "NOS", "MRP", "PKD", "DATE",
        "NO", "CODE", "PART", "ITEM", "DESC", "DESCRIPTION"
    ),
    val quantityLabelRegex: Regex = Regex(
        """(?i)(?:qty\.?|quantity|pack\s*qty)\s*[:\-]?\s*(\d+\s*(?:NOS|NO|PCS|PC|SET|SETS|UNIT|UNITS|EA|KG|G|GM|ML|L)\b\.?)"""
    ),
    val quantityStandaloneRegex: Regex = Regex(
        """(?i)\b(\d{1,5}\s*(?:NOS|NO|PCS|PC|SET|SETS|UNIT|UNITS|EA))\b\.?"""
    ),
    val quantityUnitOnlyRegex: Regex = Regex(
        """(?i)^(NOS|NO|PCS|PC|SET|SETS|UNIT|UNITS|EA)$"""
    ),
    val mrpRegex: Regex = Regex(
        """(?i)(?:M\.?R\.?P\.?\s*(?:\(?\s*incl\.?[^:]*\)?)?\s*[:\-]?\s*)?(?:Rs\.?|INR|₹|As\.?)\s*\.?\s*(\d+(?:[.,]\d{1,2})?)"""
    ),
    val mrpLabelOnlyRegex: Regex = Regex(
        """(?i)M\.?R\.?P\.?\s*[:\-]?\s*(\d+(?:[.,]\d{1,2})?)"""
    ),
    val packingDateLabelRegex: Regex = Regex(
        """(?i)(?:pkg\.?|pkd\.?|pack(?:ing|ed)?|mfg\.?|date)\s*(?:date|dt\.?|on)?\s*[:.\-]?\s*([A-Z0-9]{3,5}\.?\s*[/\-]\s*\d{2,4}|\d{1,2}[/\-]\d{2,4})"""
    ),
    val packingDateStandaloneRegex: Regex = Regex(
        """(?i)\b((?:JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|SEPT|[O0]CT|NOV|DEC)[A-Z]*\.?\s*[/\-]\s*\d{2,4}|\d{1,2}[/\-]\d{2,4})\b"""
    ),
    val manufacturerLabelRegex: Regex = Regex(
        """(?i)(?:mfg\.?\s*by|mfd\.?\s*by|mkd\.?\s*by|mktd\.?\s*by|manufactured\s*by|manufacturer|marketed\s*by|packed\s*by)\s*[:\-]?\s*(.+)"""
    ),
    val manufacturerSuffixKeywords: List<String> = listOf(
        "AUTO CENTRE", "AUTO CENTER", "AUTO PARTS", "AUTO COMPONENT",
        "INDUSTRIES", "ENTERPRISES", "PVT", "LTD", "LIMITED",
        "CORP", "CORPORATION", "WORKS", "TRADERS", "MOTORS",
        "AUTOMOBILES", "SPARES", "ENGINEERING", "CO."
    ),
    val descriptionLabelRegex: Regex = Regex(
        """(?i)(?:product\s*desc(?:ription)?|part\s*name|desc(?:ription)?|item\s*name|particulars)\s*[:\-]?\s*(.+)"""
    ),
    val brandLogoSkipWords: List<String> = listOf("SWATI", "PRECISION AUTO PARTS"),
    val ignoreNoiseLineRegex: Regex = Regex(
        """(?i).*(?:\.(?:jpe?g|png|webp|pdf)|whatsapp\s*image|%\s*[A-Z]?$|inclusive\s+of\s+all|incl\.?\s*of\s*all|of\s+all\s+ta.?es|ncuel.*ta.?[ex]?s|customer\s*care|e-?mail\s*:|@).*"""
    )
)
