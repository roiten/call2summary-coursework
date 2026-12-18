package app.gigastt.demo.domain.model

/** Аудиозапись звонка. Не знает ни о Room, ни о `Uri`. */
data class Recording(
    val id: Long = 0,
    val title: String,
    /** SAF document uri — уникальный ключ записи. */
    val fileUri: String,
    /** Время файла, мс с epoch. */
    val date: Long,
    /** Длительность, мс; 0 — ещё неизвестна. */
    val duration: Long = 0,
    val isFavourite: Boolean = false,
    val status: Status = Status.NEW
) {
    enum class Status { NEW, PROCESSING, DONE, FAILED }
}

/** Реплика расшифровки. [speaker]: 1, 2, … — номер собеседника, 0 — диаризация не дала спикера. */
data class TranscriptSegment(
    val startMs: Long,
    val endMs: Long,
    val speaker: Int,
    val text: String
)

data class Summary(val text: String)

data class AppSettings(
    val folderUri: String? = null,
    val autoTranscribe: Boolean = true,
    val autoSummary: Boolean = true,
    val consentAccepted: Boolean = false
)
