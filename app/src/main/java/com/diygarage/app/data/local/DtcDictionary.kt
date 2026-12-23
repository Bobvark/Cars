package com.diygarage.app.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class DtcEntry(
    val code: String,
    val title: String,
    val description: String,
    val severity: String = "Service soon",
    val likelyParts: List<String> = emptyList()
)

@Singleton
class DtcDictionary @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val entriesByCode: Map<String, DtcEntry> by lazy {
        runCatching {
            val raw = context.assets.open("dtc_codes.json").bufferedReader().use { it.readText() }
            json.decodeFromString<List<DtcEntry>>(raw).associateBy { it.code.uppercase() }
        }.getOrDefault(emptyMap())
    }

    fun lookup(code: String): DtcEntry {
        val normalized = code.trim().uppercase()
        return entriesByCode[normalized] ?: DtcEntry(
            code = normalized,
            title = genericFallbackTitle(normalized),
            description = "Code $normalized is not in the bundled offline dictionary. Use Ask Gemini (when online) or a factory service manual for exact Nissan Pinpoint tests.",
            severity = "Service soon",
            likelyParts = emptyList()
        )
    }

    fun allEntries(): List<DtcEntry> = entriesByCode.values.toList()

    private fun genericFallbackTitle(code: String): String {
        return when {
            code.startsWith("P0") -> "Generic Powertrain Code ($code)"
            code.startsWith("P1") -> "Manufacturer-Specific (Nissan) Code ($code)"
            code.startsWith("U") -> "Network / CAN Communication Code ($code)"
            code.startsWith("C") -> "Chassis / ABS Code ($code)"
            code.startsWith("B") -> "Body Control Code ($code)"
            else -> "Diagnostic Trouble Code ($code)"
        }
    }
}
