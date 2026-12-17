package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mihrab_studio_settings"
)

data class StudioSettingsState(
    val language: AppLanguage = AppLanguage.ARABIC,
    val darkTheme: Boolean = true,
    val multiUserTeamMode: Boolean = false,
    val activeRole: StudioRole = StudioRole.STUDIO_DIRECTOR,
    val activeReciterId: Long = 1L,
    val activeEngineerId: Long = 1L,
    val defaultSampleRate: Int = 48000,
    val defaultBitDepth: Int = 16,
    val defaultChannels: Int = 1,
    val headphoneMonitoring: Boolean = false,
    val cloudAiConsentGranted: Boolean = false,
    val pendingCrashRecoveryPath: String? = null,
    val pendingCrashRecoveryProjectId: Long = 0L
)

class StudioPreferencesDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val TEAM_MODE = booleanPreferencesKey("team_mode")
        val ACTIVE_ROLE = stringPreferencesKey("active_role")
        val ACTIVE_RECITER_ID = longPreferencesKey("active_reciter_id")
        val ACTIVE_ENGINEER_ID = longPreferencesKey("active_engineer_id")
        val SAMPLE_RATE = intPreferencesKey("default_sample_rate")
        val BIT_DEPTH = intPreferencesKey("default_bit_depth")
        val CHANNELS = intPreferencesKey("default_channels")
        val MONITORING = booleanPreferencesKey("headphone_monitoring")
        val CLOUD_AI_CONSENT = booleanPreferencesKey("cloud_ai_consent")
        val RECOVERY_PATH = stringPreferencesKey("pending_recovery_path")
        val RECOVERY_PROJECT_ID = longPreferencesKey("pending_recovery_project_id")
    }

    val settingsFlow: Flow<StudioSettingsState> = context.studioDataStore.data.map { prefs ->
        val langCode = prefs[Keys.LANGUAGE] ?: AppLanguage.ARABIC.code
        val lang = if (langCode == AppLanguage.ENGLISH.code) AppLanguage.ENGLISH else AppLanguage.ARABIC
        val roleName = prefs[Keys.ACTIVE_ROLE] ?: StudioRole.STUDIO_DIRECTOR.name
        val role = StudioRole.entries.firstOrNull { it.name == roleName } ?: StudioRole.STUDIO_DIRECTOR

        StudioSettingsState(
            language = lang,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            multiUserTeamMode = prefs[Keys.TEAM_MODE] ?: false,
            activeRole = role,
            activeReciterId = prefs[Keys.ACTIVE_RECITER_ID] ?: 1L,
            activeEngineerId = prefs[Keys.ACTIVE_ENGINEER_ID] ?: 1L,
            defaultSampleRate = prefs[Keys.SAMPLE_RATE] ?: 48000,
            defaultBitDepth = prefs[Keys.BIT_DEPTH] ?: 16,
            defaultChannels = prefs[Keys.CHANNELS] ?: 1,
            headphoneMonitoring = prefs[Keys.MONITORING] ?: false,
            cloudAiConsentGranted = prefs[Keys.CLOUD_AI_CONSENT] ?: false,
            pendingCrashRecoveryPath = prefs[Keys.RECOVERY_PATH]?.takeIf { it.isNotBlank() },
            pendingCrashRecoveryProjectId = prefs[Keys.RECOVERY_PROJECT_ID] ?: 0L
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.studioDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setTeamMode(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.TEAM_MODE] = enabled }
    }

    suspend fun setActiveRole(role: StudioRole) {
        context.studioDataStore.edit { it[Keys.ACTIVE_ROLE] = role.name }
    }

    suspend fun setActiveReciter(reciterId: Long) {
        context.studioDataStore.edit { it[Keys.ACTIVE_RECITER_ID] = reciterId }
    }

    suspend fun setAudioDefaults(sampleRate: Int, bitDepth: Int, channels: Int) {
        context.studioDataStore.edit {
            it[Keys.SAMPLE_RATE] = sampleRate
            it[Keys.BIT_DEPTH] = bitDepth
            it[Keys.CHANNELS] = channels
        }
    }

    suspend fun setHeadphoneMonitoring(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.MONITORING] = enabled }
    }

    suspend fun setCloudAiConsent(granted: Boolean) {
        context.studioDataStore.edit { it[Keys.CLOUD_AI_CONSENT] = granted }
    }

    suspend fun setPendingRecovery(filePath: String?, projectId: Long) {
        context.studioDataStore.edit {
            if (filePath.isNullOrBlank()) {
                it.remove(Keys.RECOVERY_PATH)
                it.remove(Keys.RECOVERY_PROJECT_ID)
            } else {
                it[Keys.RECOVERY_PATH] = filePath
                it[Keys.RECOVERY_PROJECT_ID] = projectId
            }
        }
    }
}
