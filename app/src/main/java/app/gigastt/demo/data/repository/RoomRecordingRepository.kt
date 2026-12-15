package app.gigastt.demo.data.repository

import androidx.room.withTransaction
import app.gigastt.demo.data.local.GigaSttDatabase
import app.gigastt.demo.data.local.entity.CallRecordEntity
import app.gigastt.demo.data.local.entity.SpeakerEntity
import app.gigastt.demo.data.local.entity.TranscriptionEntity
import app.gigastt.demo.data.local.entity.TranscriptionSegmentEntity
import app.gigastt.demo.data.mapper.toDomain
import app.gigastt.demo.data.mapper.toEntity
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingDetails
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.model.Transcription
import app.gigastt.demo.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Room-реализация [RecordingRepository].
 *
 * Все многошаговые записи (шапка расшифровки + спикеры + сегменты, смена статуса
 * вместе с результатом) идут через `withTransaction`, чтобы БД не осталась
 * в промежуточном состоянии при падении процесса.
 */
class RoomRecordingRepository(
    private val database: GigaSttDatabase
) : RecordingRepository {

    private val callDao = database.callRecordDao()
    private val transcriptionDao = database.transcriptionDao()
    private val summaryDao = database.summaryDao()

    override fun observeRecordings(): Flow<List<Recording>> =
        callDao.observeAll().map { entities -> entities.map(CallRecordEntity::toDomain) }

    override suspend fun findByUri(fileUri: String): Recording? =
        callDao.findByUri(fileUri)?.toDomain()

    override suspend fun upsertScanned(recording: Recording): Recording {
        val existing = callDao.findByUri(recording.fileUri)
        if (existing == null) {
            // INSERT OR IGNORE: при гонке двух сканирований вставится ровно одна строка.
            val newId = callDao.insert(recording.copy(status = Recording.RecordingStatus.New).toEntity())
            if (newId > 0) return recording.copy(id = newId, status = Recording.RecordingStatus.New)
            // Строку успел вставить параллельный скан — берём её.
            return callDao.findByUri(recording.fileUri)?.toDomain()
                ?: error("Не удалось зарегистрировать запись ${recording.fileUri}")
        }
        // Название/дата/размер могли измениться — обновляем, статус не трогаем.
        if (existing.title != recording.title ||
            existing.dateTime != recording.dateTime ||
            existing.sizeBytes != recording.sizeBytes
        ) {
            callDao.updateFileMeta(
                id = existing.id,
                title = recording.title,
                dateTime = recording.dateTime,
                sizeBytes = recording.sizeBytes
            )
        }
        return (callDao.findById(existing.id) ?: existing).toDomain()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeDetails(recordingId: Long): Flow<RecordingDetails> =
        callDao.observeById(recordingId).flatMapLatest { call ->
            if (call == null) {
                flowOf(RecordingDetails(Recording(title = "", fileUri = "", dateTime = 0), Transcription.Absent, null))
            } else {
                combine(
                    transcriptionDao.observeByCallId(recordingId),
                    summaryDao.observeByCallId(recordingId)
                ) { transcription, summary ->
                    DetailsSource(call, transcription, summary)
                }.flatMapLatest { source ->
                    val transcription = source.transcription
                    if (transcription == null) {
                        flowOf(
                            RecordingDetails(
                                recording = source.call.toDomain(),
                                transcription = Transcription.Absent,
                                summary = source.summary?.toDomain()
                            )
                        )
                    } else {
                        combine(
                            transcriptionDao.observeSpeakers(recordingId),
                            transcriptionDao.observeSegments(transcription.id)
                        ) { speakers, segments ->
                            RecordingDetails(
                                recording = source.call.toDomain().copy(
                                    // duration в CALL_RECORD может быть пустым, если писал только транскриптор
                                    duration = source.call.duration.takeIf { it > 0 } ?: transcription.duration
                                ),
                                transcription = Transcription.Ready(
                                    segments = segments.map { it.toDomain(numbered(speakers)) },
                                    durationMs = transcription.duration
                                ),
                                summary = source.summary?.toDomain()
                            )
                        }
                    }
                }
            }
        }

    override suspend fun setFavourite(recordingId: Long, isFavourite: Boolean) {
        callDao.setFavourite(recordingId, isFavourite)
    }

    override suspend fun delete(recordingId: Long) {
        // Каскады удаляют расшифровку, сегменты, спикеров и резюме.
        callDao.deleteById(recordingId)
    }

    override suspend fun updateStatus(recordingId: Long, status: Recording.RecordingStatus) {
        callDao.setStatus(recordingId, status.name)
    }

    override suspend fun saveTranscription(
        recordingId: Long,
        segments: List<TranscriptSegment>,
        durationMs: Long,
        speakerCodes: Map<Int, String>
    ) = database.withTransaction {
        val existing = transcriptionDao.findByCallId(recordingId)
        // REPLACE по уникальному call_id: повторная транскрибация перезаписывает шапку.
        val transcriptionId = transcriptionDao.upsertTranscription(
            TranscriptionEntity(
                id = existing?.id ?: 0,
                callId = recordingId,
                duration = durationMs,
                createdAt = System.currentTimeMillis()
            )
        )
        transcriptionDao.deleteSegments(transcriptionId)

        // Спикеры уже могли быть созданы в прошлый раз — берём существующие id.
        val existingSpeakers = transcriptionDao.speakers(recordingId).associateBy { it.speakerCode }
        val missing = speakerCodes.values.distinct()
            .filterNot { existingSpeakers.containsKey(it) }
            .map { SpeakerEntity(callId = recordingId, speakerCode = it) }
        if (missing.isNotEmpty()) transcriptionDao.insertSpeakers(missing)
        val speakersByCode = transcriptionDao.speakers(recordingId).associateBy { it.speakerCode }

        transcriptionDao.insertSegments(
            segments.map { segment ->
                TranscriptionSegmentEntity(
                    transcriptionId = transcriptionId,
                    speakerId = segment.speakerNumber
                        ?.let { speakerCodes[it] }
                        ?.let { speakersByCode[it]?.id },
                    startTime = segment.startMs,
                    endTime = segment.endMs,
                    text = segment.text
                )
            }
        )
        callDao.setDuration(recordingId, durationMs)
    }

    override suspend fun saveSummary(recordingId: Long, summary: Summary) = database.withTransaction {
        summaryDao.upsert(summary.toEntity(recordingId))
        Unit
    }

    /** Номер собеседника = его порядок в таблице SPEAKER: 1, 2, … */
    private fun numbered(speakers: List<SpeakerEntity>): Map<Long, Pair<Int, SpeakerEntity>> =
        speakers.mapIndexed { index, speaker -> speaker.id to (index + 1 to speaker) }.toMap()

    private data class DetailsSource(
        val call: CallRecordEntity,
        val transcription: TranscriptionEntity?,
        val summary: app.gigastt.demo.data.local.entity.SummaryEntity?
    )
}
