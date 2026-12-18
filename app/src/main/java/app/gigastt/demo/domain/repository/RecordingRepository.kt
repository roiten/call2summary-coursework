package app.gigastt.demo.domain.repository

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import kotlinx.coroutines.flow.Flow

interface RecordingRepository {
    fun observeAll(): Flow<List<Recording>>
    fun observeOne(id: Long): Flow<Recording?>
    fun observeSegments(id: Long): Flow<List<TranscriptSegment>>
    fun observeSummary(id: Long): Flow<Summary?>

    suspend fun get(id: Long): Recording?

    /**
     * Сохраняет запись и возвращает её id. Если запись с таким `fileUri` уже есть,
     * обновляются название, дата и длительность, а избранное и статус сохраняются.
     */
    suspend fun save(recording: Recording): Long

    suspend fun setFavourite(id: Long, value: Boolean)
    suspend fun setStatus(id: Long, status: Recording.Status)
    suspend fun hasSegments(id: Long): Boolean
    suspend fun saveSegments(id: Long, segments: List<TranscriptSegment>)
    suspend fun saveSummary(id: Long, text: String)
    suspend fun delete(id: Long)

    /** После убитого процесса записи остаются в PROCESSING — возвращаем их в NEW/DONE. */
    suspend fun resetProcessing()
}


