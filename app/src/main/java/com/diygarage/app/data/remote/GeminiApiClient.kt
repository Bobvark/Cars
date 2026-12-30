package com.diygarage.app.data.remote

import android.util.Base64
import com.diygarage.app.data.local.SecurePrefs
import com.diygarage.app.data.local.entity.DiagnosticSnapshotEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class FetchedVehicleSpecs(
    val oilWeight: String = "",
    val oilCapacityQuarts: String = "",
    val oilFilterPart: String = "",
    val drainPlugWasherPart: String = "",
    val drainPlugSizeMm: String = "",
    val drainPlugTorqueFtLbs: String = "",
    val wiperDriverInches: String = "",
    val wiperPassengerInches: String = "",
    val wiperRearInches: String = "",
    val wiperConnectorType: String = "",
    val engineAirFilterPart: String = "",
    val cabinAirFilterPart: String = "",
    val cabinFilterLocationNote: String = "",
    val brakeFluidType: String = "",
    val coolantType: String = "",
    val tireSizeAndPsi: String = ""
)

@Serializable
data class GeminiDiagnosisResult(
    val severity: String = "Service soon",
    val summary: String = "",
    val likelyCauses: List<String> = emptyList(),
    val diyChecks: List<String> = emptyList(),
    val recommendedParts: List<String> = emptyList()
)

@Serializable
data class DoorJambScanResult(
    val vin: String = "",
    val paintCode: String = "",
    val paintColorName: String = "",
    val trimCode: String = "",
    val buildDate: String = "",
    val gvwr: String = "",
    val tireSizeAndPsi: String = "",
    val transmissionOrAxle: String = ""
)

@Serializable
data class LicensePlateScanResult(
    val licensePlate: String = "",
    val stateOrRegion: String = ""
)

data class ChatTurn(
    val isUser: Boolean,
    val text: String
)

@Singleton
class GeminiApiClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val securePrefs: SecurePrefs
) {
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchVehicleSpecs(
        year: Int,
        make: String,
        model: String,
        engine: String
    ): Result<FetchedVehicleSpecs> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        if (settings.geminiApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        val prompt = """
            Provide exact OEM / standard DIY maintenance specifications for:
            Vehicle: $year $make $model ($engine)
            Return ONLY a JSON object with these exact keys (use empty string "" if rear wiper does not apply):
            {
              "oilWeight": "...",
              "oilCapacityQuarts": "...",
              "oilFilterPart": "...",
              "drainPlugWasherPart": "...",
              "drainPlugSizeMm": "...",
              "drainPlugTorqueFtLbs": "...",
              "wiperDriverInches": "...",
              "wiperPassengerInches": "...",
              "wiperRearInches": "...",
              "wiperConnectorType": "...",
              "engineAirFilterPart": "...",
              "cabinAirFilterPart": "...",
              "cabinFilterLocationNote": "...",
              "brakeFluidType": "...",
              "coolantType": "...",
              "tireSizeAndPsi": "..."
            }
        """.trimIndent()

        runCatching {
            val rawJson = callGemini(
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
                prompt = prompt,
                expectJson = true
            )
            val cleaned = stripMarkdownCodeFences(rawJson)
            json.decodeFromString<FetchedVehicleSpecs>(cleaned)
        }
    }

    suspend fun diagnoseDtc(
        vehicle: VehicleEntity,
        codesWithDescriptions: List<Pair<String, String>>,
        snapshot: DiagnosticSnapshotEntity?,
        userNote: String
    ): Result<GeminiDiagnosisResult> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        if (settings.geminiApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        val codeText = if (codesWithDescriptions.isEmpty()) {
            "None (general maintenance / symptom check)"
        } else {
            codesWithDescriptions.joinToString("\n") { (c, d) -> "- $c: $d" }
        }
        val freezeText = if (snapshot != null) {
            """
            Freeze Frame / Live Snapshot:
            - RPM: ${snapshot.rpm ?: "N/A"}
            - Coolant Temp: ${snapshot.coolantTempC?.let { "$it °C" } ?: "N/A"}
            - Speed: ${snapshot.speedKmh?.let { "$it km/h" } ?: "N/A"}
            - Short-Term Fuel Trim: ${snapshot.shortTermFuelTrimPct?.let { "$it%" } ?: "N/A"}
            - Long-Term Fuel Trim: ${snapshot.longTermFuelTrimPct?.let { "$it%" } ?: "N/A"}
            - Battery Voltage: ${snapshot.batteryVoltage?.let { "%.2f V".format(it) } ?: "N/A"}
            """.trimIndent()
        } else {
            "Freeze Frame: Not available"
        }

        val prompt = """
            You are an expert ASE Master Technician helping a DIY home mechanic.
            Vehicle: ${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine})
            Current Mileage: ${vehicle.currentOdometer} miles
            Active/Pending DTCs:
            $codeText
            $freezeText
            Owner Note: ${userNote.ifBlank { "None" }}

            Return ONLY a JSON object with these exact keys:
            {
              "severity": "Safe to drive" | "Service soon" | "Stop driving",
              "summary": "Brief 1-2 sentence plain-English overview",
              "likelyCauses": ["Cause 1 ranked most likely for this engine", "Cause 2", "Cause 3"],
              "diyChecks": ["Step 1 driveway check before buying parts", "Step 2", "Step 3"],
              "recommendedParts": ["Part Name 1", "Part Name 2"]
            }
        """.trimIndent()

        runCatching {
            val rawJson = callGemini(
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
                prompt = prompt,
                expectJson = true
            )
            val cleaned = stripMarkdownCodeFences(rawJson)
            json.decodeFromString<GeminiDiagnosisResult>(cleaned)
        }
    }

    suspend fun followUpChat(
        vehicle: VehicleEntity,
        contextSummary: String,
        history: List<ChatTurn>,
        question: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        if (settings.geminiApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        val historyText = history.joinToString("\n") { turn ->
            if (turn.isUser) "Owner: ${turn.text}" else "Mechanic: ${turn.text}"
        }
        val prompt = """
            You are an ASE Master Technician assisting with a ${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine}, ${vehicle.currentOdometer} mi).
            Context: $contextSummary
            Conversation so far:
            $historyText
            Owner's follow-up question: $question
            Give a clear, practical DIY answer.
        """.trimIndent()

        runCatching {
            callGemini(
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
                prompt = prompt,
                expectJson = false
            )
        }
    }

    suspend fun parseDoorJambPhoto(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): Result<DoorJambScanResult> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        if (settings.geminiApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        val base64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val prompt = """
            Read this vehicle driver-side door jamb certification / tire / paint sticker photo carefully.
            Extract all visible vehicle details and return ONLY a JSON object with these exact keys (use "" if not visible):
            {
              "vin": "17-character VIN if visible",
              "paintCode": "Exterior paint/color code (e.g. K23, KH3, QAB)",
              "paintColorName": "Common color name if identifiable from code/make (e.g. Brilliant Silver)",
              "trimCode": "Interior trim code (e.g. G, K)",
              "buildDate": "Manufacture date (e.g. 05/16)",
              "gvwr": "Gross Vehicle Weight Rating if shown",
              "tireSizeAndPsi": "Tire size and cold PSI if shown on placard",
              "transmissionOrAxle": "Trans/Axle code if shown"
            }
        """.trimIndent()

        runCatching {
            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", prompt) })
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", mimeType)
                                    put("data", base64)
                                })
                            })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                })
            }.toString()

            val url = "https://generativelanguage.googleapis.com/v1beta/models/${settings.geminiModel}:generateContent?key=${settings.geminiApiKey}"
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(mediaType))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Gemini API error (${response.code}): ${body.take(300)}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                val text = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content
                    ?: error("Empty Gemini response")
                json.decodeFromString<DoorJambScanResult>(stripMarkdownCodeFences(text))
            }
        }
    }

    suspend fun parseLicensePlatePhoto(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg"
    ): Result<LicensePlateScanResult> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        if (settings.geminiApiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is not configured in Settings."))
        }
        val base64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val prompt = """
            Read the vehicle license plate number in this photo.
            Return ONLY a JSON object with these exact keys:
            {
              "licensePlate": "The license plate characters in uppercase (e.g. ABC1234)",
              "stateOrRegion": "State or province if visible, otherwise empty string"
            }
        """.trimIndent()

        runCatching {
            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", prompt) })
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", mimeType)
                                    put("data", base64)
                                })
                            })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                })
            }.toString()

            val url = "https://generativelanguage.googleapis.com/v1beta/models/${settings.geminiModel}:generateContent?key=${settings.geminiApiKey}"
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(mediaType))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Gemini API error (${response.code}): ${body.take(300)}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                val text = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.content
                    ?: error("Empty Gemini response")
                json.decodeFromString<LicensePlateScanResult>(stripMarkdownCodeFences(text))
            }
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        prompt: String,
        expectJson: Boolean
    ): String {
        val payload = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put("text", prompt)
                        })
                    })
                })
            })
            if (expectJson) {
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                })
            }
        }.toString()

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(mediaType))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("Gemini API error (${response.code}): ${body.take(300)}")
            }
            val root = json.parseToJsonElement(body).jsonObject
            val candidates = root["candidates"]?.jsonArray
                ?: error("Gemini returned no candidates")
            val first = candidates.firstOrNull()?.jsonObject
                ?: error("Gemini candidates list is empty")
            val content = first["content"]?.jsonObject
                ?: error("Gemini response missing content")
            val parts = content["parts"]?.jsonArray
                ?: error("Gemini response missing parts")
            return parts.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
                ?: error("Gemini response text is empty")
        }
    }

    private fun stripMarkdownCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("```")) {
            val firstNewline = trimmed.indexOf('\n')
            val lastFence = trimmed.lastIndexOf("```")
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim()
            }
        }
        return trimmed
    }
}
