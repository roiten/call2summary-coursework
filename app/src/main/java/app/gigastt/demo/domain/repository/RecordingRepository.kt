package app.gigastt.demo.domain.repository

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import kotlinx.coroutines.flow.Flow

interface RecordingRepository {
    fun observeAll(): Flow<List<Recording>>
    /** Возвращает null, если запись удалена или не найдена. */
    fun observeOne(id: Long): Flow<Recording?>

    fun observeSegments(recordingId: Long): Flow<List<TranscriptSegment>>
    /** Пустой [Summary] означает, что резюме ещё не сохранено. */
    fun observeSummary(recordingId: Long): Flow<Summary>

    suspend fun get(id: Long): Recording?
    suspend fun getSegments(recordingId: Long): List<TranscriptSegment>
    suspend fun findByUri(uri: String): Recording?
    /** Возвращает id существующей записи для того же URI либо создаёт новую. */
    suspend fun save(recording: Recording): Long
    suspend fun setFavourite(id: Long, value: Boolean)
    suspend fun setStatus(id: Long, status: Int)
    suspend fun updateDuration(id: Long, durationMs: Long)
    suspend fun hasSegments(id: Long): Boolean
    suspend fun saveSegments(recordingId: Long, segments: List<TranscriptSegment>)
    suspend fun saveSummary(recordingId: Long, text: String)
    suspend fun deleteSummary(recordingId: Long)
    suspend fun delete(id: Long)
    /** Сбрасывает зависшие PROCESSING после перезапуска процесса. */
    suspend fun resetProcessing()
    /** Удаляет только обработку записи (сегменты и резюме), сбрасывает статус в NEW. */
    suspend fun clearResults(recordingId: Long)
    /** Удаляет все расшифровки и резюме, оставляя записи и аудиофайлы. */
    suspend fun clearResults()
}
