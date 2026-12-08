package app.gigastt.demo

import android.net.Uri
import java.util.Locale

data class Recording(
    val uri: Uri,
    val name: String,
    val modifiedAt: Long,
    val sizeBytes: Long
)

data class TranscriptTurn(
    val speaker: Int?,
    val startSeconds: Double,
    val endSeconds: Double,
    val text: String
)

sealed interface Transcription {
    data object Processing : Transcription
    data class Ready(val turns: List<TranscriptTurn>, val durationSeconds: Double) : Transcription
    data class Failed(val message: String) : Transcription
}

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

internal data class TranscriptWord(
    val text: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val speaker: UInt?
)

internal fun groupTranscriptTurns(words: List<TranscriptWord>): List<TranscriptTurn> {
    if (words.isEmpty()) return emptyList()
    if (words.none { it.speaker != null }) {
        return listOf(
            TranscriptTurn(
                null, words.first().startSeconds, words.last().endSeconds,
                words.joinToString(" ") { it.text }.trim()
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
    val turns = mutableListOf<TranscriptTurn>()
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
        turns += TranscriptTurn(
            numbering.getOrPut(speaker) { numbering.size + 1 },
            words[i].startSeconds, end, text.toString().trim()
        )
        i = j
    }
    return turns
}
