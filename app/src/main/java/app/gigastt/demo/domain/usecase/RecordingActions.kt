package app.gigastt.demo.domain.usecase

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.repository.RecordingRepository

/** «Управление записями и настройками»: избранное. */
class ToggleFavouriteUseCase(private val recordings: RecordingRepository) {
    suspend operator fun invoke(recording: Recording) {
        if (recording.id <= 0) return
        recordings.setFavourite(recording.id, !recording.isFavourite)
    }
}

/** Удаляет запись и связанные результаты (расшифровку, спикеров, резюме). */
class DeleteRecordingUseCase(private val recordings: RecordingRepository) {
    suspend operator fun invoke(recording: Recording) {
        if (recording.id <= 0) return
        recordings.delete(recording.id)
    }
}

/** «Просмотр записи и результатов обработки»: карточка записи одним потоком. */
class ObserveRecordingDetailsUseCase(private val recordings: RecordingRepository) {
    operator fun invoke(recordingId: Long) = recordings.observeDetails(recordingId)
}

/** Список записей для главного экрана. */
class ObserveRecordingsUseCase(private val recordings: RecordingRepository) {
    operator fun invoke() = recordings.observeRecordings()
}
