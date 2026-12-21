package app.gigastt.demo.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.gigastt.demo.domain.model.AppSettings
import app.gigastt.demo.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepositoryImpl(context: Context) : SettingsRepository {

    private val dataStore = context.applicationContext.settingsDataStore

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val settings: Flow<AppSettings> = safeData.map { prefs ->
        AppSettings(
            folderUri = prefs[FOLDER],
            autoTranscribe = prefs[AUTO_TRANSCRIBE] ?: true,
            autoSummary = prefs[AUTO_SUMMARY] ?: true,
            consentAccepted = prefs[CONSENT] ?: false,
            autoTranscribeEnabledAt = prefs[AUTO_TRANSCRIBE_ENABLED_AT] ?: 0L
        )
    }

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun setFolder(uri: String?) {
        dataStore.edit { prefs ->
            if (uri == null) prefs.remove(FOLDER) else prefs[FOLDER] = uri
        }
    }

    override suspend fun setAutoTranscribe(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[AUTO_TRANSCRIBE] = enabled
            if (enabled) {
                prefs[AUTO_TRANSCRIBE_ENABLED_AT] = System.currentTimeMillis()
            }
        }
    }

    override suspend fun setAutoSummary(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[AUTO_SUMMARY] = enabled }
    }

    override suspend fun setConsent(accepted: Boolean) {
        dataStore.edit { prefs -> prefs[CONSENT] = accepted }
    }

    override suspend fun setSpeakerName(recordingId: Long, speaker: Int, name: String) {
        val key = stringPreferencesKey("${speakerPrefix(recordingId)}$speaker")
        dataStore.edit { prefs ->
            val trimmed = name.trim()
            if (trimmed.isEmpty()) prefs.remove(key) else prefs[key] = trimmed
        }
    }

    override fun observeSpeakerNames(recordingId: Long): Flow<Map<Int, String>> =
        safeData.map { prefs ->
            val prefix = speakerPrefix(recordingId)
            prefs.asMap().entries
                .mapNotNull { (key, value) ->
                    val name = key.name
                    if (!name.startsWith(prefix)) return@mapNotNull null
                    val speaker = name.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
                    val text = value as? String ?: return@mapNotNull null
                    speaker to text
                }
                .toMap()
        }

    override suspend fun clearSpeakerNames(recordingId: Long) {
        val prefix = speakerPrefix(recordingId)
        dataStore.edit { prefs ->
            removeKeys(prefs) { key -> key.startsWith(prefix) }
        }
    }

    override suspend fun clearAllSpeakerNames() {
        dataStore.edit { prefs ->
            removeKeys(prefs) { key -> key.startsWith("speaker_") }
        }
    }

    private fun removeKeys(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        predicate: (String) -> Boolean
    ) {
        val keys = prefs.asMap().keys.filter { predicate(it.name) }
        for (key in keys) {
            @Suppress("UNCHECKED_CAST")
            prefs.remove(key as Preferences.Key<Any>)
        }
    }

    private fun speakerPrefix(recordingId: Long): String = "speaker_${recordingId}_"

    private companion object {
        val FOLDER = stringPreferencesKey("folder_uri")
        val AUTO_TRANSCRIBE = booleanPreferencesKey("auto_transcribe")
        val AUTO_TRANSCRIBE_ENABLED_AT = longPreferencesKey("auto_transcribe_enabled_at")
        val AUTO_SUMMARY = booleanPreferencesKey("auto_summary")
        val CONSENT = booleanPreferencesKey("consent")
    }
}
