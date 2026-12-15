package app.gigastt.demo.domain.repository

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingDetails
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import kotlinx.coroutines.flow.Flow

/**
 * Единственная точка доступа domain-слоя к записям звонков и их результатам.
 *
 * Реализация живёт в слое data (Room + SAF), domain видит только этот интерфейс —
 * поэтому здесь нет ни `Uri`, ни `Entity`, ни `Dao`.
 */
interface RecordingRepository {

    /** Все зарегистрированные записи, новые сверху. */
    fun observeRecordings(): Flow<List<Recording>>

    /** Запись по SAF-uri; `null`, если файл ещё не регистрировали. */
    suspend fun findByUri(fileUri: String): Recording?

    /**
     * Регистрирует новую запись либо обновляет название/дату/размер уже известной.
     * Возвращает запись с заполненным `id`.
     */
    suspend fun upsertScanned(recording: Recording): Recording

    /** Карточка записи: запись + расшифровка + резюме (реактивно). */
    fun observeDetails(recordingId: Long): Flow<RecordingDetails>

    suspend fun setFavourite(recordingId: Long, isFavourite: Boolean)

    /** Удаляет запись вместе с расшифровкой, сегментами, спикерами и резюме. */
    suspend fun delete(recordingId: Long)

    suspend fun updateStatus(recordingId: Long, status: Recording.RecordingStatus)

    /**
     * Сохраняет расшифровку целиком: шапку, спикеров и сегменты.
     * Вызывается после распознавания — тем же транзакционным путём.
     */
    suspend fun saveTranscription(
        recordingId: Long,
        segments: List<TranscriptSegment>,
        durationMs: Long,
        speakerCodes: Map<Int, String>
    )

    suspend fun saveSummary(recordingId: Long, summary: Summary)
}
