package app.gigastt.demo.data

import android.content.Context
import app.gigastt.demo.domain.model.AppSettings
import app.gigastt.demo.domain.repository.SettingsRepository

class SettingsRepositoryImpl(context: Context) : SettingsRepository {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    override fun get() = AppSettings(
        folderUri = prefs.getString(FOLDER, null),
        autoTranscribe = prefs.getBoolean(AUTO_TRANSCRIBE, true),
        autoSummary = prefs.getBoolean(AUTO_SUMMARY, true),
        consentAccepted = prefs.getBoolean(CONSENT, false)
    )

    override fun setFolder(uri: String?) = prefs.edit().putString(FOLDER, uri).apply()
    override fun setAutoTranscribe(value: Boolean) {
        prefs.edit()
            .putBoolean(AUTO_TRANSCRIBE, value)
            .also { editor ->
                // Запоминаем момент включения, чтобы воркер не трогал старые файлы
                if (value) editor.putLong(AUTO_TRANSCRIBE_ENABLED_AT, System.currentTimeMillis())
            }
            .apply()
    }

    override fun autoTranscribeEnabledAt(): Long =
        prefs.getLong(AUTO_TRANSCRIBE_ENABLED_AT, 0L)
    override fun setAutoSummary(value: Boolean) = prefs.edit().putBoolean(AUTO_SUMMARY, value).apply()
    override fun setConsent(value: Boolean) = prefs.edit().putBoolean(CONSENT, value).apply()

    private companion object {
        const val FOLDER = "folder_uri"
        const val AUTO_TRANSCRIBE = "auto_transcribe"
        const val AUTO_TRANSCRIBE_ENABLED_AT = "auto_transcribe_enabled_at"
        const val AUTO_SUMMARY = "auto_summary"
        const val CONSENT = "consent"
    }
}
