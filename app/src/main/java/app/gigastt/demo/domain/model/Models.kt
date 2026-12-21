package app.gigastt.demo.domain.model

/**
 * Доменные модели приложения. Не зависят от Android/Room/Compose.
 */

/** Числовые коды статуса записи. Хранятся в БД как INTEGER. */
object RecordingStatus {
    /** Файл добавлен, но ещё не обработан. */
    const val NEW = 0
    /** Идёт распознавание или формирование резюме. */
    const val PROCESSING = 1
    /** Есть расшифровка (и, возможно, резюме). */
    const val DONE = 2
    /** Обработка завершилась ошибкой. */
    const val FAILED = 3
}

data class Recording(
    val id: Long,
    val title: String,
    val fileUri: String,
    /** Время изменения/создания файла в миллисекундах эпохи. */
    val date: Long,
    /** Длительность аудио в миллисекундах. 0 — ещё неизвестна. */
    val duration: Long,
    val isFavourite: Boolean = false,
    val status: Int = RecordingStatus.NEW,
    /** Короткий текст для списка: начало резюме или первая реплика. */
    val preview: String = "",
    val hasSummary: Boolean = false,
    val hasTranscript: Boolean = false
)

data class TranscriptSegment(
    val startMs: Long,
    val endMs: Long,
    val speaker: Int,
    val text: String
)

data class Summary(
    val text: String = ""
)

data class AppSettings(
    val folderUri: String? = null,
    val autoTranscribe: Boolean = true,
    val autoSummary: Boolean = true,
    val consentAccepted: Boolean = false,
    /** Момент включения авторасшифровки: старые файлы не обрабатываем автоматически. */
    val autoTranscribeEnabledAt: Long = 0L
)
