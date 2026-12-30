package com.diygarage.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val nextcloudUrl: String = DEFAULT_NEXTCLOUD_URL,
    val nextcloudUsername: String = "",
    val nextcloudAppPassword: String = "",
    val autoSyncNextcloud: Boolean = false,
    val syncServerUrl: String = "",
    val syncServerToken: String = "",
    val autoSyncServer: Boolean = false,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0
) {
    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        const val DEFAULT_NEXTCLOUD_URL = "https://your-nextcloud-server.example/remote.php/dav/calendars/username/tasks/"
        val AVAILABLE_GEMINI_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )
    }
}

@Singleton
class SecurePrefs @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "diy_garage_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun current(): AppSettings = _settings.value

    private fun loadSettings(): AppSettings {
        return AppSettings(
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: "",
            geminiModel = prefs.getString(KEY_GEMINI_MODEL, AppSettings.DEFAULT_GEMINI_MODEL)
                ?: AppSettings.DEFAULT_GEMINI_MODEL,
            nextcloudUrl = prefs.getString(KEY_NC_URL, AppSettings.DEFAULT_NEXTCLOUD_URL)
                ?: AppSettings.DEFAULT_NEXTCLOUD_URL,
            nextcloudUsername = prefs.getString(KEY_NC_USER, "") ?: "",
            nextcloudAppPassword = prefs.getString(KEY_NC_PASS, "") ?: "",
            autoSyncNextcloud = prefs.getBoolean(KEY_NC_AUTO_SYNC, false),
            syncServerUrl = prefs.getString(KEY_SYNC_URL, "") ?: "",
            syncServerToken = prefs.getString(KEY_SYNC_TOKEN, "") ?: "",
            autoSyncServer = prefs.getBoolean(KEY_SYNC_AUTO, false),
            reminderHour = prefs.getInt(KEY_REMINDER_HOUR, 9),
            reminderMinute = prefs.getInt(KEY_REMINDER_MINUTE, 0)
        )
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putString(KEY_GEMINI_API_KEY, updated.geminiApiKey.trim())
            .putString(KEY_GEMINI_MODEL, updated.geminiModel.trim())
            .putString(KEY_NC_URL, updated.nextcloudUrl.trim())
            .putString(KEY_NC_USER, updated.nextcloudUsername.trim())
            .putString(KEY_NC_PASS, updated.nextcloudAppPassword)
            .putBoolean(KEY_NC_AUTO_SYNC, updated.autoSyncNextcloud)
            .putString(KEY_SYNC_URL, updated.syncServerUrl.trim())
            .putString(KEY_SYNC_TOKEN, updated.syncServerToken)
            .putBoolean(KEY_SYNC_AUTO, updated.autoSyncServer)
            .putInt(KEY_REMINDER_HOUR, updated.reminderHour)
            .putInt(KEY_REMINDER_MINUTE, updated.reminderMinute)
            .apply()
        _settings.value = updated
    }

    companion object {
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_NC_URL = "nc_url"
        private const val KEY_NC_USER = "nc_user"
        private const val KEY_NC_PASS = "nc_pass"
        private const val KEY_NC_AUTO_SYNC = "nc_auto_sync"
        private const val KEY_SYNC_URL = "sync_server_url"
        private const val KEY_SYNC_TOKEN = "sync_server_token"
        private const val KEY_SYNC_AUTO = "sync_server_auto"
        private const val KEY_REMINDER_HOUR = "reminder_hour"
        private const val KEY_REMINDER_MINUTE = "reminder_minute"
    }
}
