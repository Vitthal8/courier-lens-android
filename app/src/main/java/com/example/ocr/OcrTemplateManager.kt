package com.example.ocr

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class OcrFieldRole(val displayName: String) {
    CONSIGNEE_NAME("Consignee Name"),
    ADDRESS_LINE("Delivery Address"),
    CITY_STATE_PIN("City / State / PIN"),
    PHONE("Phone Number"),
    AWB_NUMBER("AWB / Barcode"),
    COURIER_PARTNER("Courier Partner"),
    REFERENCE_NUMBER("Reference / Order No"),
    IGNORE("Ignore Line / Area");

    companion object {
        fun fromName(name: String): OcrFieldRole {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ADDRESS_LINE
        }
    }
}

data class OcrDetectedLine(
    val index: Int,
    val text: String,
    val leftRatio: Float = 0f,
    val topRatio: Float = 0f,
    val rightRatio: Float = 1f,
    val bottomRatio: Float = 0.1f,
    val assignedRole: OcrFieldRole = OcrFieldRole.ADDRESS_LINE
)

data class OcrTemplateRule(
    val lineIndex: Int,
    val sampleText: String,
    val role: OcrFieldRole,
    val leftRatio: Float = 0f,
    val topRatio: Float = 0f,
    val rightRatio: Float = 1f,
    val bottomRatio: Float = 0.1f
)

data class OcrTemplateConfig(
    val isTemplateActive: Boolean = false,
    val autoRotateSideways: Boolean = true,
    val ignoreNoticeHeaders: Boolean = true,
    val ignoreSenderFooter: Boolean = true,
    val samplePhotoPath: String? = null,
    val defaultCourier: String = "",
    val rules: List<OcrTemplateRule> = emptyList(),
    val customIgnoredPhrases: Set<String> = emptySet()
)

object OcrTemplateManager {
    private const val PREFS_NAME = "courier_ocr_template_prefs"
    private const val KEY_CONFIG_JSON = "ocr_template_config_json"

    @Volatile
    private var cachedConfig: OcrTemplateConfig? = null

    fun loadConfig(context: Context): OcrTemplateConfig {
        cachedConfig?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawJson = prefs.getString(KEY_CONFIG_JSON, null)
        if (rawJson.isNullOrBlank()) {
            val defaultConfig = OcrTemplateConfig()
            cachedConfig = defaultConfig
            return defaultConfig
        }
        return try {
            val obj = JSONObject(rawJson)
            val rulesArray = obj.optJSONArray("rules") ?: JSONArray()
            val rules = mutableListOf<OcrTemplateRule>()
            for (i in 0 until rulesArray.length()) {
                val rObj = rulesArray.getJSONObject(i)
                rules.add(
                    OcrTemplateRule(
                        lineIndex = rObj.optInt("lineIndex", i),
                        sampleText = rObj.optString("sampleText", ""),
                        role = OcrFieldRole.fromName(rObj.optString("role", OcrFieldRole.ADDRESS_LINE.name)),
                        leftRatio = rObj.optDouble("leftRatio", 0.0).toFloat(),
                        topRatio = rObj.optDouble("topRatio", 0.0).toFloat(),
                        rightRatio = rObj.optDouble("rightRatio", 1.0).toFloat(),
                        bottomRatio = rObj.optDouble("bottomRatio", 0.1).toFloat()
                    )
                )
            }

            val ignoredArray = obj.optJSONArray("customIgnoredPhrases") ?: JSONArray()
            val ignoredSet = mutableSetOf<String>()
            for (i in 0 until ignoredArray.length()) {
                val phrase = ignoredArray.optString(i, "").trim()
                if (phrase.isNotEmpty()) ignoredSet.add(phrase)
            }

            val loaded = OcrTemplateConfig(
                isTemplateActive = obj.optBoolean("isTemplateActive", false),
                autoRotateSideways = obj.optBoolean("autoRotateSideways", true),
                ignoreNoticeHeaders = obj.optBoolean("ignoreNoticeHeaders", true),
                ignoreSenderFooter = obj.optBoolean("ignoreSenderFooter", true),
                samplePhotoPath = obj.optString("samplePhotoPath", "").takeIf { it.isNotEmpty() },
                defaultCourier = obj.optString("defaultCourier", ""),
                rules = rules,
                customIgnoredPhrases = ignoredSet
            )
            cachedConfig = loaded
            loaded
        } catch (_: Exception) {
            val fallback = OcrTemplateConfig()
            cachedConfig = fallback
            fallback
        }
    }

    fun saveConfig(context: Context, config: OcrTemplateConfig) {
        cachedConfig = config
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("isTemplateActive", config.isTemplateActive)
            put("autoRotateSideways", config.autoRotateSideways)
            put("ignoreNoticeHeaders", config.ignoreNoticeHeaders)
            put("ignoreSenderFooter", config.ignoreSenderFooter)
            put("samplePhotoPath", config.samplePhotoPath ?: "")
            put("defaultCourier", config.defaultCourier)

            val rulesArray = JSONArray()
            config.rules.forEach { rule ->
                val rObj = JSONObject().apply {
                    put("lineIndex", rule.lineIndex)
                    put("sampleText", rule.sampleText)
                    put("role", rule.role.name)
                    put("leftRatio", rule.leftRatio.toDouble())
                    put("topRatio", rule.topRatio.toDouble())
                    put("rightRatio", rule.rightRatio.toDouble())
                    put("bottomRatio", rule.bottomRatio.toDouble())
                }
                rulesArray.put(rObj)
            }
            put("rules", rulesArray)

            val ignoredArray = JSONArray()
            config.customIgnoredPhrases.forEach { phrase ->
                ignoredArray.put(phrase)
            }
            put("customIgnoredPhrases", ignoredArray)
        }
        prefs.edit().putString(KEY_CONFIG_JSON, obj.toString()).apply()
    }

    fun resetConfig(context: Context): OcrTemplateConfig {
        val defaultConfig = OcrTemplateConfig()
        saveConfig(context, defaultConfig)
        return defaultConfig
    }
}
