package app.gigastt.demo.domain.repository

import app.gigastt.demo.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun setFolder(uri: String?)
    suspend fun setAutoTranscribe(enabled: Boolean)
    suspend fun setAutoSummary(enabled: Boolean)
    suspend fun setConsent(accepted: Boolean)
    suspend fun setSpeakerName(recordingId: Long, speaker: Int, name: String)
    fun observeSpeakerNames(recordingId: Long): Flow<Map<Int, String>>
    suspend fun clearSpeakerNames(recordingId: Long)
    suspend fun clearAllSpeakerNames()
}
