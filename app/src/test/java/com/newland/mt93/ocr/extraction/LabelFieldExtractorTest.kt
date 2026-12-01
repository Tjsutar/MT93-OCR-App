package com.newland.mt93.ocr.extraction

import com.newland.mt93.ocr.model.OcrBlock
import com.newland.mt93.ocr.model.OcrDocument
import com.newland.mt93.ocr.model.OcrLine
import com.newland.mt93.ocr.model.ProcessType
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelFieldExtractorTest {

    private val extractor = LabelFieldExtractor()

    @Test
    fun extractsReferenceSampleLabelFields() {
        val raw = """
            Product Number: 1195WG
            Quantity: 1 NOS
            Product Description: SEAT CLEATCHER WEGO/JUPITER
            MRP: Rs.162.00
            Packing Date: OCT./26
            Manufacturer: NEW KAPOOR AUTO CENTRE
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("SEAT CLEATCHER WEGO/JUPITER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("OCT./26", result.packingDate)
        assertEquals("NEW KAPOOR AUTO CENTRE", result.manufacturer)
        assertEquals(raw, result.rawOcrText)
    }

    @Test
    fun extractsUnlabeledLayoutVariationsDynamically() {
        val raw = """
            1195WG
            SEAT CLEATCHER WEGO/JUPITER
            1 NOS
            Rs.162.00
            OCT./26
            NEW KAPOOR AUTO CENTRE
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("SEAT CLEATCHER WEGO/JUPITER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("OCT./26", result.packingDate)
        assertEquals("NEW KAPOOR AUTO CENTRE", result.manufacturer)
    }

    @Test
    fun preservesUncertainOcrCharactersWithoutSilentCorrection() {
        val raw = """
            Product Number: II95WG
            Quantity: O1 NOS
            MRP: Rs.162.00
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("II95WG", result.productCode)
        assertEquals(raw, result.rawOcrText)
    }

    @Test
    fun handlesPartiallyObstructedLabelGracefully() {
        val raw = """
            1195WG
            Rs.162.00
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("162.00", result.mrp)
        assertEquals("", result.packingDate)
    }

    @Test
    fun extractsRealWorldNoisyOcrWithSplitQuantityAndPkdOnPrefix() {
        val raw = """
            Teb Settings
            P.NO.
            PKD. ON.0CT./26lnclustve of al taes)
            M.R.P. Rs.162.00
            WEGOIJUPITER
            SEAT CLEATCHER
            1195WG
            1
            NOS
            PRECISIOW AUTO PARTS
            QTY.
            WhatsApp Image 2026-11-29 at 09,43.27 (1).jpeg
            45% D
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("WEGOIJUPITER SEAT CLEATCHER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("0CT./26", result.packingDate)
        assertEquals("PRECISIOW AUTO PARTS", result.manufacturer)
        assertEquals(raw, result.rawOcrText)
    }

    @Test
    fun ignoresQtyHeaderAfterPNoAndExtractsMkdByManufacturer() {
        val raw = """
            P.NO. QTY.
            1195WG 1 NOS
            SEAT CLEATCHER
            WEGO/JUPITER
            M.R.P. Rs.162.00
            PKD. ON.0cT/26
            (lnclusive of all taxes
            Mkd By : NEW KAPOOR AUTasENTRE (
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc, processType = ProcessType.OUT)

        assertEquals(ProcessType.OUT, result.processType)
        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("SEAT CLEATCHER WEGO/JUPITER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("0cT/26", result.packingDate)
        assertEquals("NEW KAPOOR AUTasENTRE (", result.manufacturer)
    }

    @Test
    fun extractsPartNameAndSkipsTopRightBrandLogo() {
        val raw = """
            SWATI
            PRECISION AUTO PARTS
            P.NO. QTY.
            1195WG 1 NOS
            SEAT CLEATCHER
            WEGO/JUPITER
            M.R.P. Rs.162.00
            PKD. ON.OCT./26 (Inclusive of all taxes)
            Mkd. By : NEW KAPOOR AUTO CENTRE (R)
            1071-1072/14, Hardhyan Singh Road, New Delhi-110005
            Customer Care No. 09654326478, E-mail : swati.nkac@gmail.com
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("SEAT CLEATCHER WEGO/JUPITER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("OCT./26", result.packingDate)
        assertEquals("NEW KAPOOR AUTO CENTRE (R)", result.manufacturer)
    }

    @Test
    fun neverPicksGarbledPkdLineAsPartName() {
        val raw = """
            P.NO. QTY.
            1195WG 1 NOS
            PKD. ON.0CT /6
            SEAT CLEATCHER
            WEGO/JUPITER
            M.R.P. Rs.162.00
            0CT./26
            Mkd. By : NEW KAPOOR AUTO CENTRE
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("SEAT CLEATCHER WEGO/JUPITER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("0CT./26", result.packingDate)
        assertEquals("NEW KAPOOR AUTO CENTRE", result.manufacturer)
    }

    @Test
    fun stripsCodeAndQtyFromSharedLineAndIgnoresGarbledTaxLine() {
        val raw = """
            P.NO. QTY.
            1195WG 1 NOS SEAT CLEATCHER
            WEGO/JUPITER
            M.R.P. Rs.162.00
            PKD. ON.OCT /26
            (Inclusive of all ta:es
        """.trimIndent()

        val doc = docFromLines(raw.lines())
        val result = extractor.extract(doc)

        assertEquals("1195WG", result.productCode)
        assertEquals("1 NOS", result.quantity)
        assertEquals("SEAT CLEATCHER WEGO/JUPITER", result.productDescription)
        assertEquals("162.00", result.mrp)
        assertEquals("OCT /26", result.packingDate)
        assertEquals("", result.manufacturer)
    }

    private fun docFromLines(lines: List<String>): OcrDocument {
        val ocrLines = lines.map { OcrLine(text = it.trim()) }
        return OcrDocument(
            fullText = lines.joinToString("\n"),
            blocks = listOf(OcrBlock(text = lines.joinToString("\n"), lines = ocrLines))
        )
    }
}
