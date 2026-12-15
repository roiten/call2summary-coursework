package app.gigastt.demo.data.mapper

import app.gigastt.demo.data.local.entity.CallRecordEntity
import app.gigastt.demo.data.local.entity.SpeakerEntity
import app.gigastt.demo.data.local.entity.SummaryEntity
import app.gigastt.demo.data.local.entity.TranscriptionSegmentEntity
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment

/**
 * Преобразования Entity ⇄ доменная модель.
 * Единственное место, где слои знаний пересекаются — остальной код их не смешивает.
 */
internal fun CallRecordEntity.toDomain(): Recording = Recording(
    id = id,
    title = title,
    fileUri = fileUri,
    dateTime = dateTime,
    duration = duration,
    isFavourite = isFavourite,
    status = Recording.RecordingStatus.fromStorage(status),
    sizeBytes = sizeBytes
)

internal fun Recording.toEntity(): CallRecordEntity = CallRecordEntity(
    id = id,
    title = title,
    fileUri = fileUri,
    duration = duration,
    dateTime = dateTime,
    isFavourite = isFavourite,
    status = status.name,
    sizeBytes = sizeBytes
)

internal fun SummaryEntity.toDomain(): Summary = Summary(text = text, createdAt = createdAt)

internal fun Summary.toEntity(callId: Long): SummaryEntity = SummaryEntity(
    callId = callId,
    text = text,
    createdAt = createdAt ?: System.currentTimeMillis()
)

/**
 * Собирает доменный сегмент из строки БД.
 * [speakersById] нужен, чтобы подставить номер и имя собеседника.
 */
internal fun TranscriptionSegmentEntity.toDomain(
    speakersById: Map<Long, Pair<Int, SpeakerEntity>>
): TranscriptSegment {
    val speaker = speakerId?.let { speakersById[it] }
    return TranscriptSegment(
        id = id,
        speakerId = speakerId,
        speakerNumber = speaker?.first,
        speakerName = speaker?.second?.speakerName,
        startMs = startTime,
        endMs = endTime,
        text = text
    )
}
