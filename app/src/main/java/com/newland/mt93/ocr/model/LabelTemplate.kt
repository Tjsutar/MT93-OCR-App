package com.newland.mt93.ocr.model

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Defines a configurable label extraction template.
 * Users can select a built-in template or add custom templates at runtime.
 */
data class LabelTemplate(
    val id: String,
    val name: String,
    val productCodeKeywords: String = "P.NO.,Product Number,Product Code,Part No",
    val quantityKeywords: String = "QTY.,Quantity,Qty",
    val mrpKeywords: String = "M.R.P.,MRP,Rs.,INR",
    val packingDateKeywords: String = "PKD. ON.,PKD.,Packing Date,Mfg Date",
    val manufacturerKeywords: String = "Mkd. By,Mfd. By,Mfg. By,Manufacturer",
    val brandLogoSkipWords: String = "SWATI,PRECISION AUTO PARTS",
    val isCustom: Boolean = false
) {
    fun toExtractionConfig(): ExtractionConfig {
        val base = ExtractionConfig()
        val mfgKeys = manufacturerKeywords.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val mfgRegex = if (mfgKeys.isNotEmpty()) {
            val escaped = mfgKeys.joinToString("|") { Regex.escape(it).replace("\\ ", "\\s*") }
            Regex("""(?i)(?:$escaped)\s*[:\-]?\s*(.+)""")
        } else {
            base.manufacturerLabelRegex
        }

        val skipWords = brandLogoSkipWords.split(",")
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }

        return base.copy(
            manufacturerLabelRegex = mfgRegex,
            brandLogoSkipWords = skipWords
        )
    }
}

object TemplateRepository {
    private const val PREFS_NAME = "mt93_templates"
    private const val KEY_CUSTOM_TEMPLATES = "custom_templates_json"
    private const val KEY_SELECTED_TEMPLATE_ID = "selected_template_id"

    val builtInTemplates: List<LabelTemplate> = listOf(
        LabelTemplate(
            id = "swati_auto",
            name = "Swati / Auto Parts (Default)",
            productCodeKeywords = "P.NO.,Product Number,Part No",
            quantityKeywords = "QTY.,Quantity",
            mrpKeywords = "M.R.P.,MRP,Rs.",
            packingDateKeywords = "PKD. ON.,PKD.,Packing Date",
            manufacturerKeywords = "Mkd. By,Mfd. By,Mfg. By,Manufacturer",
            brandLogoSkipWords = "SWATI,PRECISION AUTO PARTS"
        ),
        LabelTemplate(
            id = "generic_standard",
            name = "Generic Product Label",
            productCodeKeywords = "Product Code,Item Code,SKU,Code",
            quantityKeywords = "Qty,Quantity,Units",
            mrpKeywords = "MRP,Price,Rs.,INR",
            packingDateKeywords = "Packing Date,Pkg Date,Mfg Date,Date",
            manufacturerKeywords = "Manufactured By,Mfg By,Marketed By,Packed By",
            brandLogoSkipWords = ""
        )
    )

    fun loadAllTemplates(context: Context): List<LabelTemplate> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CUSTOM_TEMPLATES, null) ?: return builtInTemplates
        val custom = mutableListOf<LabelTemplate>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                custom.add(
                    LabelTemplate(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        productCodeKeywords = obj.optString("productCodeKeywords", ""),
                        quantityKeywords = obj.optString("quantityKeywords", ""),
                        mrpKeywords = obj.optString("mrpKeywords", ""),
                        packingDateKeywords = obj.optString("packingDateKeywords", ""),
                        manufacturerKeywords = obj.optString("manufacturerKeywords", ""),
                        brandLogoSkipWords = obj.optString("brandLogoSkipWords", ""),
                        isCustom = true
                    )
                )
            }
        }
        return builtInTemplates + custom
    }

    fun saveCustomTemplate(context: Context, template: LabelTemplate): List<LabelTemplate> {
        val existingCustom = loadAllTemplates(context).filter { it.isCustom }.toMutableList()
        existingCustom.removeAll { it.id == template.id }
        existingCustom.add(template.copy(isCustom = true))

        val arr = JSONArray()
        existingCustom.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("productCodeKeywords", t.productCodeKeywords)
                    put("quantityKeywords", t.quantityKeywords)
                    put("mrpKeywords", t.mrpKeywords)
                    put("packingDateKeywords", t.packingDateKeywords)
                    put("manufacturerKeywords", t.manufacturerKeywords)
                    put("brandLogoSkipWords", t.brandLogoSkipWords)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_TEMPLATES, arr.toString())
            .apply()

        return builtInTemplates + existingCustom
    }

    fun getSelectedTemplateId(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_TEMPLATE_ID, builtInTemplates.first().id)
            ?: builtInTemplates.first().id
    }

    fun setSelectedTemplateId(context: Context, id: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_TEMPLATE_ID, id)
            .apply()
    }
}
