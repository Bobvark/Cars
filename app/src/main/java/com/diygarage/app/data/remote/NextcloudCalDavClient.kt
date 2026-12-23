package com.diygarage.app.data.remote

import com.diygarage.app.data.local.SecurePrefs
import com.diygarage.app.data.local.entity.MaintenanceTaskEntity
import com.diygarage.app.data.local.entity.VehicleEntity
import com.diygarage.app.data.local.entity.VehicleSpecEntity
import com.diygarage.app.domain.MaintenanceCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NextcloudCalDavClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val securePrefs: SecurePrefs
) {
    private val calendarMediaType = "text/calendar; charset=utf-8".toMediaType()
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()

    suspend fun testConnection(
        url: String,
        username: String,
        appPassword: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (url.isBlank() || username.isBlank() || appPassword.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter Nextcloud URL, username, and app password."))
        }
        runCatching {
            val cleanUrl = url.trim().let { if (it.endsWith("/")) it else "$it/" }
            val auth = Credentials.basic(username.trim(), appPassword)
            val propfindBody = """
                <?xml version="1.0" encoding="utf-8" ?>
                <d:propfind xmlns:d="DAV:">
                  <d:prop>
                    <d:displayname />
                  </d:prop>
                </d:propfind>
            """.trimIndent()

            val request = Request.Builder()
                .url(cleanUrl)
                .header("Authorization", auth)
                .header("Depth", "0")
                .method("PROPFIND", propfindBody.toRequestBody(xmlMediaType))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    in 200..299 -> "Connected to Nextcloud CalDAV (HTTP ${response.code})"
                    401, 403 -> error("Authentication failed (HTTP ${response.code}). Check username & App Password.")
                    404 -> error("Calendar URL not found (HTTP 404). Verify the CalDAV tasks URL.")
                    else -> error("Nextcloud returned HTTP ${response.code}: ${response.message}")
                }
            }
        }
    }

    suspend fun upsertTaskTodo(
        task: MaintenanceTaskEntity,
        vehicle: VehicleEntity,
        spec: VehicleSpecEntity?,
        dueDateMillis: Long,
        completed: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        val settings = securePrefs.current()
        if (settings.nextcloudUrl.isBlank() || settings.nextcloudUsername.isBlank() || settings.nextcloudAppPassword.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Nextcloud CalDAV credentials are not configured in Settings."))
        }

        val uid = task.nextcloudUid?.takeIf { it.isNotBlank() } ?: "diygarage-${task.vehicleId}-${task.id}-${UUID.randomUUID()}"
        val baseUrl = settings.nextcloudUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        val targetUrl = "$baseUrl$uid.ics"
        val icsPayload = buildVTodoIcs(
            uid = uid,
            task = task,
            vehicle = vehicle,
            spec = spec,
            dueDateMillis = dueDateMillis,
            completed = completed,
            reminderHour = settings.reminderHour,
            reminderMinute = settings.reminderMinute
        )

        runCatching {
            val auth = Credentials.basic(settings.nextcloudUsername.trim(), settings.nextcloudAppPassword)
            val request = Request.Builder()
                .url(targetUrl)
                .header("Authorization", auth)
                .put(icsPayload.toRequestBody(calendarMediaType))
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("CalDAV PUT failed (HTTP ${response.code}): ${response.message}")
                }
                uid
            }
        }
    }

    fun buildVTodoIcs(
        uid: String,
        task: MaintenanceTaskEntity,
        vehicle: VehicleEntity,
        spec: VehicleSpecEntity?,
        dueDateMillis: Long,
        completed: Boolean,
        reminderHour: Int = 9,
        reminderMinute: Int = 0
    ): String {
        val zone = ZoneId.systemDefault()
        val dueLocalDate = Instant.ofEpochMilli(dueDateMillis).atZone(zone).toLocalDate()
        val dueDateTime = ZonedDateTime.of(
            dueLocalDate.year,
            dueLocalDate.monthValue,
            dueLocalDate.dayOfMonth,
            reminderHour,
            reminderMinute,
            0,
            0,
            zone
        )
        val utcFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        val localFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        val nowUtc = ZonedDateTime.now(ZoneId.of("UTC")).format(utcFormatter)
        val dueLocalStr = dueDateTime.format(localFormatter)

        val summary = "[${vehicle.nickname}] ${task.title} Due"
        val amazonUrl = MaintenanceCalculator.primaryAmazonSearchUrl(task, vehicle, spec)
        val specLines = MaintenanceCalculator.resolveTaskPartsAndSpecs(task, vehicle, spec)
            .joinToString("\\n") { (k, v) -> "$k: $v" }
        val description = buildString {
            append("${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine})\\n")
            if (specLines.isNotBlank()) append("$specLines\\n")
            if (task.toolsNeeded.isNotBlank()) append("Tools: ${task.toolsNeeded}\\n")
            append("Amazon Search: $amazonUrl")
        }

        val statusBlock = if (completed) {
            "STATUS:COMPLETED\r\nPERCENT-COMPLETE:100\r\nCOMPLETED:$nowUtc"
        } else {
            "STATUS:NEEDS-ACTION"
        }

        return buildString {
            append("BEGIN:VCALENDAR\r\n")
            append("VERSION:2.0\r\n")
            append("PRODID:-//DIY Garage//Android//EN\r\n")
            append("BEGIN:VTODO\r\n")
            append("UID:$uid\r\n")
            append("DTSTAMP:$nowUtc\r\n")
            append("SUMMARY:${escapeIcsText(summary)}\r\n")
            append("DUE;TZID=${zone.id}:$dueLocalStr\r\n")
            append("DESCRIPTION:${escapeIcsText(description)}\r\n")
            append("$statusBlock\r\n")
            append("END:VTODO\r\n")
            append("END:VCALENDAR\r\n")
        }
    }

    private fun escapeIcsText(text: String): String {
        return text
            .replace(",", "\\,")
            .replace(";", "\\;")
    }
}
