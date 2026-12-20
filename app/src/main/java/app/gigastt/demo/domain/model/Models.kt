package app.gigastt.demo.domain.model

/**
 * Доменные модели приложения. Не зависят от Android/Room/Compose.
 */
data class Recording(
    val id: Long,
    val title: String,
    val fileUri: String,
    /** Время изменения/создания файла в миллисекундах эпохи. */
    val date: Long,
    /** Длительность аудио в миллисекундах. 0 — ещё неизвестна. */
    val duration: Long,
    val isFavourite: Boolean = false,
    val status: Status = Status.NEW,
    /** Короткий текст для списка: начало резюме или первая реплика. */
    val preview: String = "",
    val hasSummary: Boolean = false,
    val hasTranscript: Boolean = false
) {
    enum class Status {
        /** Файл добавлен, но ещё не обработан. */
        NEW,
        /** Идёт распознавание или формирование резюме. */
        PROCESSING,
        /** Есть расшифровка (и, возможно, резюме). */
        DONE,
        /** Обработка завершилась ошибкой. */
        FAILED;

        companion object {
            fun fromStored(value: String?): Status =
                entries.firstOrNull { it.name == value } ?: NEW
        }
    }
}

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
