package app.gigastt.demo

import app.gigastt.demo.domain.model.Speaker
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.model.Transcription
import java.util.Locale

// Доменные модели (Recording, Transcription, Summary, RecordingDetails) — единственный
// источник правды; presentation их только показывает, поэтому отдельные UI-модели не нужны.

internal data class AudioDocument(
    val documentId: String,
    val name: String,
    val mimeType: String?,
    val modifiedAt: Long,
    val sizeBytes: Long
)

private val audioExtensions = setOf(
    "wav", "wave", "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "webm", "mka"
)

internal fun isAudioFile(name: String, mimeType: String?): Boolean {
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    if (mime == "vnd.android.document/directory") return false
    return mime?.startsWith("audio/") == true ||
        mime == "application/ogg" || mime == "video/webm" ||
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in audioExtensions
}

internal fun sortedAudioDocuments(documents: List<AudioDocument>): List<AudioDocument> =
    documents.filter { isAudioFile(it.name, it.mimeType) }.sortedWith(
        compareByDescending<AudioDocument> { it.modifiedAt }
            .thenBy { it.name.lowercase(Locale.ROOT) }
            .thenBy { it.name }
            .thenBy { it.documentId }
    )

/**
 * Слово из движка распознавания. Оставлено здесь, потому что это формат ответа
 * нативного движка, а не доменная модель: склейка слов в реплики — тоже
 * ответственность слоя, который общается с движком.
 */
internal data class TranscriptWord(
    val text: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val speaker: UInt?
)

/**
 * Склеивает слова в реплики по спикерам и паузам.
 * Время переводится в миллисекунды — так его хранит `TRANSCRIPTION_SEGMENT`.
 */
internal fun groupTranscriptSegments(words: List<TranscriptWord>): List<TranscriptSegment> {
    if (words.isEmpty()) return emptyList()
    if (words.none { it.speaker != null }) {
        return listOf(
            TranscriptSegment(
                speakerNumber = null,
                startMs = (words.first().startSeconds * 1000).toLong(),
                endMs = (words.last().endSeconds * 1000).toLong(),
                text = words.joinToString(" ") { it.text }.trim()
            )
        )
    }

    val speakers = words.map { it.speaker }.toMutableList()
    for (i in 1 until speakers.size - 1) {
        val previous = speakers[i - 1]
        if (previous != null && previous == speakers[i + 1]) speakers[i] = previous
    }
    var last = speakers.firstOrNull { it != null }
    for (i in speakers.indices) {
        val speaker = speakers[i]
        if (speaker == null) speakers[i] = last else last = speaker
    }

    val numbering = LinkedHashMap<UInt, Int>()
    val segments = mutableListOf<TranscriptSegment>()
    var i = 0
    while (i < words.size) {
        val speaker = checkNotNull(speakers[i])
        var end = words[i].endSeconds
        val text = StringBuilder(words[i].text)
        var j = i + 1
        while (j < words.size && speakers[j] == speaker && words[j].startSeconds - end < 1.0) {
            text.append(' ').append(words[j].text)
            end = words[j].endSeconds
            j++
        }
        segments += TranscriptSegment(
            speakerNumber = numbering.getOrPut(speaker) { numbering.size + 1 },
            startMs = (words[i].startSeconds * 1000).toLong(),
            endMs = (end * 1000).toLong(),
            text = text.toString().trim()
        )
        i = j
    }
    return segments
}
