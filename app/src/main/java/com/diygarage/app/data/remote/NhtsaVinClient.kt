package com.diygarage.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class VinDecodeResult(
    val vin: String,
    val year: Int?,
    val make: String,
    val model: String,
    val engine: String
)

@Serializable
private data class NhtsaResponse(
    @SerialName("Results") val results: List<NhtsaVariable> = emptyList()
)

@Serializable
private data class NhtsaVariable(
    @SerialName("Variable") val variable: String? = null,
    @SerialName("Value") val value: String? = null
)

@Singleton
class NhtsaVinClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun decodeVin(vin: String): Result<VinDecodeResult> = withContext(Dispatchers.IO) {
        val cleanVin = vin.trim().uppercase()
        if (cleanVin.length != 17) {
            return@withContext Result.failure(IllegalArgumentException("VIN must be 17 characters"))
        }
        runCatching {
            val request = Request.Builder()
                .url("https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVin/$cleanVin?format=json")
                .get()
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("NHTSA API returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val parsed = json.decodeFromString<NhtsaResponse>(body)
                val map = parsed.results
                    .filter { !it.variable.isNullOrBlank() && !it.value.isNullOrBlank() && it.value != "null" }
                    .associate { it.variable!! to it.value!!.trim() }

                val year = map["Model Year"]?.toIntOrNull()
                val make = map["Make"].orEmpty()
                val model = map["Model"].orEmpty()
                val displacement = map["Displacement (L)"]
                val cylinders = map["Engine Number of Cylinders"]
                val engineModel = map["Engine Model"]

                val engineParts = buildList {
                    if (!displacement.isNullOrBlank()) add("${displacement}L")
                    if (!engineModel.isNullOrBlank()) add(engineModel)
                    if (!cylinders.isNullOrBlank()) add("${cylinders}-cyl")
                }

                if (make.isBlank() && model.isBlank()) {
                    error("Could not decode vehicle details for VIN $cleanVin")
                }

                VinDecodeResult(
                    vin = cleanVin,
                    year = year,
                    make = make,
                    model = model,
                    engine = engineParts.joinToString(" ").ifBlank { "Unknown Engine" }
                )
            }
        }
    }
}
