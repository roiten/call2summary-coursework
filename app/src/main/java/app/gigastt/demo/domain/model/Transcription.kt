package app.gigastt.demo.domain.model

/**
 * Реплика расшифровки: одна строка таблицы `TRANSCRIPTION_SEGMENT`.
 *
 * Время — миллисекунды, как в ER-диаграмме (`start_time`/`end_time` INTEGER).
 */
data class TranscriptSegment(
    /** `TRANSCRIPTION_SEGMENT.id`; `0` — сегмент ещё не сохранён. */
    val id: Long = 0,
    /** `SPEAKER.id`; `null` — диаризация не дала спикера. */
    val speakerId: Long? = null,
    /** Номер собеседника для отображения (1, 2, …). */
    val speakerNumber: Int? = null,
    /** `SPEAKER.speaker_name` — имя, если пользователь его задал. */
    val speakerName: String? = null,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/** Состояние расшифровки записи (таблица `TRANSCRIPTION` + её сегменты). */
sealed interface Transcription {
    data object Absent : Transcription

    data object Processing : Transcription

    data class Ready(
        val segments: List<TranscriptSegment>,
        val durationMs: Long
    ) : Transcription

    data class Failed(val message: String) : Transcription
}

/**
 * Собеседник записи (таблица `SPEAKER`).
 * `speakerCode` — стабильный идентификатор из диаризации (например `S1`).
 */
data class Speaker(
    val id: Long = 0,
    val speakerCode: String,
    val speakerName: String? = null,
    val phoneNumber: String? = null
)

/** Краткое содержание записи (таблица `SUMMARY`). */
data class Summary(
    val text: String,
    val createdAt: Long? = null
) {
    val isEmpty: Boolean get() = text.isBlank()
}

/**
 * Полная карточка записи для экрана деталей — модель из sequence-диаграммы
 * «Просмотр записи и результатов обработки»: запись + расшифровка + резюме.
 */
data class RecordingDetails(
    val recording: Recording,
    val transcription: Transcription,
    val summary: Summary?
)
