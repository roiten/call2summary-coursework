package app.gigastt.demo.domain.usecase

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.model.Transcription
import app.gigastt.demo.domain.repository.RecordingRepository
import kotlinx.coroutines.flow.first

/**
 * Конвейер обработки одной записи по sequence-диаграмме
 * «Транскрибация и формирование краткого содержания».
 *
 * Собственная логика («нужна ли транскрибация», «можно ли строить резюме»,
 * «какой статус записать») живёт здесь, а не во ViewModel и не в Worker:
 * поэтому UI и фоновая обработка вызывают один и тот же код.
 *
 * Сами движки передаются лямбдами — domain не знает ни про gigastt, ни про MLC.
 */
class ProcessRecordingUseCase(
    private val recordings: RecordingRepository
) {

    /** Результат распознавания: сегменты + длительность + коды спикеров (`номер → код`). */
    data class RecognitionOutput(
        val segments: List<TranscriptSegment>,
        val durationMs: Long,
        val speakerCodes: Map<Int, String>
    )

    /**
     * Расшифровывает запись и сохраняет результат, затем (если разрешено) строит резюме.
     *
     * @param transcribe распознавание речи для конкретной записи.
     * @param summarize формирование краткого содержания по расшифровке.
     * @param autoSummary строить ли резюме автоматически (настройка `auto_summary_enabled`).
     */
    suspend operator fun invoke(
        recording: Recording,
        transcribe: suspend (Recording) -> RecognitionOutput,
        summarize: suspend (List<TranscriptSegment>) -> String?,
        autoSummary: Boolean
    ): ProcessingResult {
        require(recording.id > 0) { "Запись должна быть зарегистрирована в БД перед обработкой" }

        // Шаг 1: транскрибация — только если её ещё нет (иначе повторно не распознаём).
        val existing = recordings.observeDetails(recording.id).first().transcription
        if (existing !is Transcription.Ready) {
            try {
                recordings.updateStatus(recording.id, Recording.RecordingStatus.Transcribing)
                val output = transcribe(recording)
                recordings.saveTranscription(
                    recordingId = recording.id,
                    segments = output.segments,
                    durationMs = output.durationMs,
                    speakerCodes = output.speakerCodes
                )
            } catch (failure: Exception) {
                recordings.updateStatus(recording.id, Recording.RecordingStatus.Failed)
                return ProcessingResult(transcriptionSaved = false, summarySaved = false, error = failure)
            }
        }
        recordings.updateStatus(recording.id, Recording.RecordingStatus.Transcribed)

        if (!autoSummary) {
            return ProcessingResult(transcriptionSaved = true, summarySaved = false, error = null)
        }

        // Шаг 2: резюме — только при непустой расшифровке.
        val details = recordings.observeDetails(recording.id).first()
        val segments = (details.transcription as? Transcription.Ready)?.segments.orEmpty()
        if (segments.isEmpty()) {
            return ProcessingResult(transcriptionSaved = true, summarySaved = false, error = null)
        }
        return try {
            recordings.updateStatus(recording.id, Recording.RecordingStatus.Summarizing)
            val text = summarize(segments)
            if (text.isNullOrBlank()) {
                recordings.updateStatus(recording.id, Recording.RecordingStatus.Transcribed)
                ProcessingResult(transcriptionSaved = true, summarySaved = false, error = null)
            } else {
                recordings.saveSummary(recording.id, Summary(text = text, createdAt = System.currentTimeMillis()))
                recordings.updateStatus(recording.id, Recording.RecordingStatus.Done)
                ProcessingResult(transcriptionSaved = true, summarySaved = true, error = null)
            }
        } catch (failure: Exception) {
            // Расшифровка уже сохранена — она ценна сама по себе, статус не роняем в Failed.
            recordings.updateStatus(recording.id, Recording.RecordingStatus.Transcribed)
            ProcessingResult(transcriptionSaved = true, summarySaved = false, error = failure)
        }
    }

    data class ProcessingResult(
        val transcriptionSaved: Boolean,
        val summarySaved: Boolean,
        val error: Throwable?
    )
}
