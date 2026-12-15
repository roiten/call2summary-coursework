package app.gigastt.demo.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.gigastt.demo.domain.model.Settings
import app.gigastt.demo.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** DataStore объявляется один раз на процесс, иначе второй экземпляр упадёт. */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "audio_settings")

/**
 * Реализация [SettingsRepository] на androidx DataStore — как в sequence-диаграммах,
 * где настройки читаются/пишутся через `DS = DataStore`, а не через таблицу БД.
 */
class DataStoreSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private object Keys {
        val audioDirUri = stringPreferencesKey("audio_dir_uri")
        val autoTranscribe = booleanPreferencesKey("auto_transcribe_enabled")
        val autoSummary = booleanPreferencesKey("auto_summary_enabled")
        val consent = booleanPreferencesKey("consent_accepted")
        val createdAt = longPreferencesKey("created_at")
    }

    override fun observeSettings(): Flow<Settings> = context.settingsDataStore.data.map { prefs ->
        Settings(
            audioDirUri = prefs[Keys.audioDirUri],
            autoTranscribeEnabled = prefs[Keys.autoTranscribe] ?: true,
            autoSummaryEnabled = prefs[Keys.autoSummary] ?: true,
            consentAccepted = prefs[Keys.consent] ?: false,
            createdAt = prefs[Keys.createdAt] ?: 0
        )
    }

    override suspend fun current(): Settings = observeSettings().first()

    override suspend fun setAudioDirUri(uri: String?) = edit { prefs ->
        if (uri == null) prefs.remove(Keys.audioDirUri) else prefs[Keys.audioDirUri] = uri
    }

    override suspend fun setConsentAccepted(accepted: Boolean) = edit { prefs ->
        prefs[Keys.consent] = accepted
    }

    override suspend fun setAutoTranscribeEnabled(enabled: Boolean) = edit { prefs ->
        prefs[Keys.autoTranscribe] = enabled
    }

    override suspend fun setAutoSummaryEnabled(enabled: Boolean) = edit { prefs ->
        prefs[Keys.autoSummary] = enabled
    }

    /** Каждая запись проставляет `created_at`, если он ещё не задан (аналог `AUDIO_SETTINGS.created_at`). */
    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsDataStore.edit { prefs ->
            if (prefs[Keys.createdAt] == null) prefs[Keys.createdAt] = System.currentTimeMillis()
            block(prefs)
        }
    }
}
