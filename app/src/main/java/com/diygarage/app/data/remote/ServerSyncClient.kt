package com.diygarage.app.data.remote

import com.diygarage.app.data.backup.GarageBackupBundle
import com.diygarage.app.data.local.SecurePrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServerSyncClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val securePrefs: SecurePrefs
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(baseUrl: String, token: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter your 4Car Garage server URL."))
        }
        runCatching {
            val healthReq = Request.Builder().url("$clean/api/health").get().build()
            okHttpClient.newCall(healthReq).execute().use { res ->
                if (!res.isSuccessful) error("Health check failed (HTTP ${res.code})")
            }

            val authReqBuilder = Request.Builder().url("$clean/api/sync").get()
            if (token.isNotBlank()) {
                authReqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }
            okHttpClient.newCall(authReqBuilder.build()).execute().use { res ->
                when (res.code) {
                    in 200..299 -> "Connected to 4Car Garage Server!"
                    401, 403 -> error("Invalid Sync Token (HTTP ${res.code})")
                    else -> error("Server returned HTTP ${res.code}")
                }
            }
        }
    }

    suspend fun syncBundle(localJsonBundle: String): Result<String> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        val clean = settings.syncServerUrl.trim().trimEnd('/')
        if (clean.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Server URL is not configured in Settings."))
        }
        runCatching {
            val reqBuilder = Request.Builder()
                .url("$clean/api/sync")
                .post(localJsonBundle.toRequestBody(jsonMediaType))
            if (settings.syncServerToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${settings.syncServerToken.trim()}")
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("Sync failed (HTTP ${res.code}): ${body.take(200)}")
                }
                // Validate JSON parses cleanly
                json.decodeFromString<GarageBackupBundle>(body)
                body
            }
        }
    }
}
