package app.gigastt.demo.domain.repository

import app.gigastt.demo.domain.model.Settings
import kotlinx.coroutines.flow.Flow

/** Настройки приложения: папка с записями, флаги автообработки, согласие. */
interface SettingsRepository {
    fun observeSettings(): Flow<Settings>

    suspend fun current(): Settings

    suspend fun setAudioDirUri(uri: String?)

    suspend fun setConsentAccepted(accepted: Boolean)

    suspend fun setAutoTranscribeEnabled(enabled: Boolean)

    suspend fun setAutoSummaryEnabled(enabled: Boolean)
}
