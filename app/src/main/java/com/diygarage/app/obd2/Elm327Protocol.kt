package com.diygarage.app.obd2

import kotlin.math.roundToInt

data class ImReadinessResult(
    val milOn: Boolean,
    val dtcCount: Int,
    val allReady: Boolean,
    val summary: String
)

data class VoltageCheckResult(
    val voltage: Double,
    val isWarning: Boolean,
    val warningMessage: String?
)

object Elm327Protocol {
    val INIT_COMMANDS = listOf(
        "ATZ",
        "ATE0",
        "ATL0",
        "ATS0",
        "ATH0",
        "ATSP0"
    )

    fun parseVoltage(raw: String): Double? {
        val match = Regex("""(\d+(?:\.\d+)?)\s*V?""", RegexOption.IGNORE_CASE).find(raw.trim())
        return match?.groupValues?.get(1)?.toDoubleOrNull()
    }

    fun evaluateVoltage(voltage: Double, engineRunning: Boolean): VoltageCheckResult {
        return if (engineRunning) {
            if (voltage < 13.5) {
                VoltageCheckResult(
                    voltage = voltage,
                    isWarning = true,
                    warningMessage = "Alternator output low (${"%.2f".format(voltage)}V < 13.5V while running)"
                )
            } else {
                VoltageCheckResult(voltage = voltage, isWarning = false, warningMessage = null)
            }
        } else {
            if (voltage < 12.2) {
                VoltageCheckResult(
                    voltage = voltage,
                    isWarning = true,
                    warningMessage = "Battery voltage low (${"%.2f".format(voltage)}V < 12.2V with engine off)"
                )
            } else {
                VoltageCheckResult(voltage = voltage, isWarning = false, warningMessage = null)
            }
        }
    }

    fun parseDtcResponse(raw: String, modeByte: String): List<String> {
        val cleaned = normalizeHex(raw)
        if (cleaned.isEmpty() || raw.contains("NO DATA", ignoreCase = true)) return emptyList()

        // Expected response prefix: "43" for mode 03, "47" for mode 07
        val expectedPrefix = when (modeByte) {
            "03" -> "43"
            "07" -> "47"
            else -> ""
        }
        val idx = if (expectedPrefix.isNotEmpty()) cleaned.indexOf(expectedPrefix) else 0
        val payload = if (idx >= 0) cleaned.substring(idx + expectedPrefix.length) else cleaned

        // Note: On ISO 15765-4 CAN, byte after 43/47 may be DTC count if length % 4 == 2.
        val hexBody = if (payload.length >= 2 && payload.length % 4 == 2) {
            payload.substring(2)
        } else {
            payload
        }

        val codes = mutableListOf<String>()
        var i = 0
        while (i + 3 < hexBody.length) {
            val word = hexBody.substring(i, i + 4)
            i += 4
            if (word == "0000") continue
            val firstNibble = word[0].digitToIntOrNull(16) ?: continue
            val prefix = when ((firstNibble shr 2) and 0x03) {
                0 -> 'P'
                1 -> 'C'
                2 -> 'B'
                else -> 'U'
            }
            val secondChar = (firstNibble and 0x03).toString(16).uppercase()
            codes.add("$prefix$secondChar${word.substring(1).uppercase()}")
        }
        return codes.distinct()
    }

    fun parseRpm(raw: String): Int? {
        val bytes = extractPidBytes(raw, expectedHeader = listOf("410C", "420C"), minBytes = 2) ?: return null
        return ((bytes[0] * 256) + bytes[1]) / 4
    }

    fun parseCoolantTempC(raw: String): Int? {
        val bytes = extractPidBytes(raw, expectedHeader = listOf("4105", "4205"), minBytes = 1) ?: return null
        return bytes[0] - 40
    }

    fun parseSpeedKmh(raw: String): Int? {
        val bytes = extractPidBytes(raw, expectedHeader = listOf("410D", "420D"), minBytes = 1) ?: return null
        return bytes[0]
    }

    fun parseFuelTrimPct(raw: String): Double? {
        val bytes = extractPidBytes(raw, expectedHeader = listOf("4106", "4107", "4206", "4207"), minBytes = 1) ?: return null
        val pct = (bytes[0] - 128) * 100.0 / 128.0
        return (pct * 10.0).roundToInt() / 10.0
    }

    fun parseDistanceSinceClearMiles(raw: String): Int? {
        val bytes = extractPidBytes(raw, expectedHeader = listOf("4131"), minBytes = 2) ?: return null
        val km = (bytes[0] * 256) + bytes[1]
        return (km * 0.621371).roundToInt()
    }

    fun parseImReadiness(raw: String): ImReadinessResult? {
        val bytes = extractPidBytes(raw, expectedHeader = listOf("4101"), minBytes = 4) ?: return null
        val milOn = (bytes[0] and 0x80) != 0
        val dtcCount = bytes[0] and 0x7F
        // Byte C = supported continuous/non-continuous monitors, Byte D = incomplete monitors (1 = incomplete)
        val incompleteMask = bytes[3] and bytes[2]
        val allReady = incompleteMask == 0 && !milOn
        val summary = buildString {
            append(if (milOn) "MIL ON" else "MIL OFF")
            append(" • $dtcCount DTC(s)")
            append(if (allReady) " • Emissions Ready" else " • Monitors Incomplete")
        }
        return ImReadinessResult(
            milOn = milOn,
            dtcCount = dtcCount,
            allReady = allReady,
            summary = summary
        )
    }

    fun parseVin(raw: String): String? {
        val cleaned = normalizeHex(raw)
        if (cleaned.isEmpty() || raw.contains("NO DATA", ignoreCase = true)) return null
        val marker = cleaned.indexOf("4902")
        val payload = if (marker >= 0) cleaned.substring(marker + 6) else cleaned
        val chars = StringBuilder()
        var i = 0
        while (i + 1 < payload.length) {
            val byteVal = payload.substring(i, i + 2).toIntOrNull(16)
            i += 2
            if (byteVal != null && byteVal in 0x30..0x5A) {
                chars.append(byteVal.toChar())
            }
        }
        val candidate = chars.toString().filter { it.isLetterOrDigit() }
        return candidate.takeIf { it.length >= 17 }?.takeLast(17)
    }

    private fun extractPidBytes(raw: String, expectedHeader: List<String>, minBytes: Int): List<Int>? {
        val cleaned = normalizeHex(raw)
        if (cleaned.isEmpty() || raw.contains("NO DATA", ignoreCase = true)) return null
        var body = cleaned
        for (header in expectedHeader) {
            val idx = cleaned.indexOf(header)
            if (idx >= 0) {
                body = cleaned.substring(idx + header.length)
                break
            }
        }
        // Skip optional freeze frame number byte for Mode 02 if 42xx00...
        val bytes = mutableListOf<Int>()
        var i = 0
        while (i + 1 < body.length) {
            val b = body.substring(i, i + 2).toIntOrNull(16) ?: break
            bytes.add(b)
            i += 2
        }
        return if (bytes.size >= minBytes) bytes else null
    }

    private fun normalizeHex(raw: String): String {
        return raw
            .replace("\r", "")
            .replace("\n", "")
            .replace(">", "")
            .replace(" ", "")
            .filter { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }
            .uppercase()
    }
}
