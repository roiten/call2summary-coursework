package app.gigastt.demo.data

import androidx.room.withTransaction
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RecordingRepositoryImpl(
    private val db: AppDatabase
) : RecordingRepository {

    private val dao = db.recordingDao()

    override fun observeAll(): Flow<List<Recording>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    override fun observeOne(id: Long): Flow<Recording?> =
        dao.observeOne(id).map { it?.toModel() }

    override fun observeSegments(id: Long): Flow<List<TranscriptSegment>> =
        dao.observeSegments(id).map { list ->
            list.map { TranscriptSegment(it.startMs, it.endMs, it.speaker, it.text) }
        }

    override fun observeSummary(id: Long): Flow<Summary?> =
        dao.observeSummary(id).map { it?.let { s -> Summary(s.text) } }

    override suspend fun get(id: Long): Recording? = dao.get(id)?.toModel()

    override suspend fun save(recording: Recording): Long {
        val existing = dao.findByUri(recording.fileUri)
        if (existing != null) {
            dao.updateMeta(existing.id, recording.title, recording.date, recording.duration.takeIf { it > 0 } ?: existing.duration)
            return existing.id
        }
        val id = dao.insert(recording.toEntity())
        return if (id > 0) id else dao.findByUri(recording.fileUri)?.id ?: error("Запись не сохранена")
    }

    override suspend fun setFavourite(id: Long, value: Boolean) = dao.setFavourite(id, value)

    override suspend fun setStatus(id: Long, status: Recording.Status) = dao.setStatus(id, status.name)

    override suspend fun saveSegments(id: Long, segments: List<TranscriptSegment>) {
        db.withTransaction {
            dao.deleteSegments(id)
            dao.insertSegments(segments.map { SegmentEntity(0, id, it.startMs, it.endMs, it.speaker, it.text) })
        }
    }

    override suspend fun hasSegments(id: Long): Boolean = dao.segmentCount(id) > 0

    override suspend fun saveSummary(id: Long, text: String) = dao.saveSummary(SummaryEntity(id, text))

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun resetProcessing() = dao.resetProcessing()

    private fun RecordingEntity.toModel() = Recording(
        id = id,
        title = title,
        fileUri = fileUri,
        date = date,
        duration = duration,
        isFavourite = isFavourite,
        status = runCatching { Recording.Status.valueOf(status) }.getOrDefault(Recording.Status.NEW)
    )

    private fun Recording.toEntity() = RecordingEntity(
        id = id,
        title = title,
        fileUri = fileUri,
        date = date,
        duration = duration,
        isFavourite = isFavourite,
        status = status.name
    )
}

