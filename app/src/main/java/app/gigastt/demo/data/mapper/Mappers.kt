package app.gigastt.demo.data.mapper

import app.gigastt.demo.data.local.RecordingEntity
import app.gigastt.demo.data.local.RecordingWithPreview
import app.gigastt.demo.data.local.SegmentEntity
import app.gigastt.demo.data.local.SummaryEntity
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment

fun RecordingEntity.toModel(preview: String = ""): Recording = Recording(
    id = id,
    title = title,
    fileUri = fileUri,
    date = date,
    duration = duration,
    isFavourite = isFavourite,
    status = Recording.Status.fromStored(status),
    preview = preview
)

fun RecordingWithPreview.toModel(): Recording {
    val summaryText = summaryPreview?.takeIf { it.isNotBlank() }
    val segmentText = segmentPreview?.takeIf { it.isNotBlank() }
    val previewText = summaryText ?: segmentText ?: ""
    return recording.toModel(preview = firstMeaningfulLine(previewText)).copy(
        hasSummary = summaryText != null,
        hasTranscript = segmentText != null
    )
}

fun Recording.toEntity(): RecordingEntity = RecordingEntity(
    id = id,
    title = title,
    fileUri = fileUri,
    date = date,
    duration = duration,
    isFavourite = isFavourite,
    status = status.name
)

fun SegmentEntity.toModel(): TranscriptSegment = TranscriptSegment(
    startMs = startMs,
    endMs = endMs,
    speaker = speaker,
    text = text
)

fun TranscriptSegment.toEntity(recordingId: Long): SegmentEntity = SegmentEntity(
    recordingId = recordingId,
    startMs = startMs,
    endMs = endMs,
    speaker = speaker,
    text = text
)

fun SummaryEntity.toModel(): Summary = Summary(text = text)

private fun firstMeaningfulLine(text: String): String =
    text.lineSequence()
        .map { it.trim().trimStart('-', '•', '*', ' ').trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.take(140)
        ?: ""
