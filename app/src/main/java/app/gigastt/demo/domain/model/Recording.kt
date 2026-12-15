package app.gigastt.demo.domain.model

/**
 * Аудиозапись звонка (таблица `CALL_RECORD` в ER-диаграмме).
 *
 * Доменная модель не знает ни о Room, ни о `Uri` — на границе слоя данных
 * строковое значение `fileUri` превращается в `Uri` уже в presentation-слое.
 */
data class Recording(
    /** `CALL_RECORD.id`; `0` — запись ещё не сохранена в БД. */
    val id: Long = 0,
    /** `CALL_RECORD.title` — отображаемое имя файла. */
    val title: String,
    /** `CALL_RECORD.file_uri` — уникальный ключ (SAF document uri). */
    val fileUri: String,
    /** `CALL_RECORD.datetime` — время записи, мс с epoch. */
    val dateTime: Long,
    /** `CALL_RECORD.duration` — длительность, мс; `0` — ещё неизвестна. */
    val duration: Long = 0,
    /** `CALL_RECORD.is_favourite` */
    val isFavourite: Boolean = false,
    /** `CALL_RECORD.status` */
    val status: RecordingStatus = RecordingStatus.New,
    /** Размер исходного файла в байтах — не в БД, нужен только для отображения. */
    val sizeBytes: Long = 0
) {
    /**
     * Статус конвейера обработки (`CALL_RECORD.status`).
     * Порядок объявления важен: по нему считается «продвинутость» статуса.
     */
    enum class RecordingStatus {
        /** Файл зарегистрирован, обработки не было. */
        New,

        /** Идёт распознавание речи. */
        Transcribing,

        /** Распознавание завершено. */
        Transcribed,

        /** Идёт формирование краткого содержания. */
        Summarizing,

        /** Готовы и расшифровка, и резюме. */
        Done,

        /** Обработка завершилась ошибкой (текст — в `CALL_RECORD.status`). */
        Failed;

        /** Можно ли приступать к транскрибации. */
        val allowsTranscription: Boolean
            get() = this == New || this == Failed || this == Done

        /** Можно ли строить резюме — нужна готовая расшифровка. */
        val allowsSummary: Boolean
            get() = this == Transcribed || this == Done

        companion object {
            /** Разбор значения из БД (в т.ч. неизвестных версий схемы). */
            fun fromStorage(value: String?): RecordingStatus =
                entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: New
        }
    }
}
