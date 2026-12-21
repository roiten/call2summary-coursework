package app.gigastt.demo.data.repository

import app.gigastt.demo.data.local.AppDatabase
import app.gigastt.demo.data.local.RecordingDao
import app.gigastt.demo.data.local.SummaryEntity
import app.gigastt.demo.data.mapper.toEntity
import app.gigastt.demo.data.mapper.toModel
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RecordingRepositoryImpl(db: AppDatabase) : RecordingRepository {

    private val dao: RecordingDao = db.recordingDao()

    override fun observeAll(): Flow<List<Recording>> =
        dao.observeAllWithPreview().map { rows -> rows.map { it.toModel() } }

    override fun observeOne(id: Long): Flow<Recording?> =
        dao.observeOne(id).map { entity -> entity?.toModel() }

    override fun observeSegments(recordingId: Long): Flow<List<TranscriptSegment>> =
        dao.observeSegments(recordingId).map { list -> list.map { it.toModel() } }

    override fun observeSummary(recordingId: Long): Flow<Summary> =
        dao.observeSummary(recordingId).map { entity -> entity?.toModel() ?: Summary("") }

    override suspend fun get(id: Long): Recording? = dao.get(id)?.toModel()

    override suspend fun getSegments(recordingId: Long): List<TranscriptSegment> =
        dao.getSegments(recordingId).map { it.toModel() }

    override suspend fun findByUri(uri: String): Recording? = dao.findByUri(uri)?.toModel()

    override suspend fun save(recording: Recording): Long {
        val existing = dao.findByUri(recording.fileUri)
        if (existing != null) {
            dao.updateMeta(existing.id, recording.title, recording.date, recording.duration)
            return existing.id
        }
        val inserted = dao.insert(recording.toEntity())
        if (inserted != -1L) return inserted
        val raced = dao.findByUri(recording.fileUri)
        return raced?.id ?: throw IllegalStateException("Не удалось сохранить запись в базу.")
    }

    override suspend fun setFavourite(id: Long, value: Boolean) {
        dao.setFavourite(id, value)
    }

    override suspend fun setStatus(id: Long, status: Int) {
        dao.setStatus(id, status)
    }

    override suspend fun updateDuration(id: Long, durationMs: Long) {
        dao.updateDuration(id, durationMs)
    }

    override suspend fun hasSegments(id: Long): Boolean = dao.segmentCount(id) > 0

    override suspend fun saveSegments(recordingId: Long, segments: List<TranscriptSegment>) {
        dao.replaceSegments(recordingId, segments.map { it.toEntity(recordingId) })
    }

    override suspend fun saveSummary(recordingId: Long, text: String) {
        dao.saveSummary(SummaryEntity(recordingId, text))
    }

    override suspend fun deleteSummary(recordingId: Long) {
        dao.deleteSummary(recordingId)
    }

    override suspend fun delete(id: Long) {
        dao.delete(id)
    }

    override suspend fun resetProcessing() {
        dao.resetProcessing()
    }

    override suspend fun clearResults(recordingId: Long) {
        dao.clearRecordingResults(recordingId)
    }

    override suspend fun clearResults() {
        dao.clearResults()
    }
}
