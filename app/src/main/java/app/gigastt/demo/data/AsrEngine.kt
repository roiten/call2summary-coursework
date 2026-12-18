package app.gigastt.demo.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import app.gigastt.demo.ModelStore
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.service.SpeechRecognizer
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import uniffi.gigastt_uniffi.Engine

/**
 * Распознавание речи GigaAM v3 с диаризацией (gigastt-uniffi).
 * Один поток на процесс: две тяжёлые модели не должны делить память телефона.
 */
class AsrEngine(private val context: Context) : SpeechRecognizer {

    override suspend fun transcribe(fileUri: String): List<TranscriptSegment> = withContext(dispatcher) {
        ensureActive()
        val uri = Uri.parse(fileUri)
        val temporary = File.createTempFile("recording-", "." + extensionFor(uri), context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            } ?: throw IOException("Не удалось открыть аудиозапись. Проверьте доступ к папке.")
            ensureActive()
            val engine = engine ?: Engine(ModelStore.dir(context).absolutePath).also { engine = it }
            val transcript = engine.transcribeFile(temporary.absolutePath)
            ensureActive()
            groupWords(transcript.words.map { Word(it.text, it.startS, it.endS, it.speaker) })
        } finally {
            temporary.delete()
        }
    }

    private fun extensionFor(uri: Uri): String {
        val fromName = uri.lastPathSegment?.substringAfterLast('.', "").orEmpty()
        if (fromName.length in 1..10 && fromName.all { it.isLetterOrDigit() }) return fromName
        val mime = context.contentResolver.getType(uri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    }

    internal class Word(val text: String, val start: Double, val end: Double, val speaker: UInt?)

    /** Склеивает слова в реплики по спикерам и паузам; собеседники нумеруются 1, 2, … по первому появлению. */
    internal fun groupWords(words: List<Word>): List<TranscriptSegment> {
        if (words.isEmpty()) return emptyList()
        if (words.none { it.speaker != null }) {
            return listOf(
                TranscriptSegment(
                    (words.first().start * 1000).toLong(),
                    (words.last().end * 1000).toLong(),
                    0,
                    words.joinToString(" ") { it.text }.trim()
                )
            )
        }
        val speakers = words.map { it.speaker }.toMutableList()
        var last = speakers.firstOrNull { it != null }
        for (i in speakers.indices) {
            if (speakers[i] == null) speakers[i] = last else last = speakers[i]
        }
        val numbering = LinkedHashMap<UInt, Int>()
        val segments = mutableListOf<TranscriptSegment>()
        var i = 0
        while (i < words.size) {
            val speaker = checkNotNull(speakers[i])
            var end = words[i].end
            val text = StringBuilder(words[i].text)
            var j = i + 1
            while (j < words.size && speakers[j] == speaker && words[j].start - end < 1.0) {
                text.append(' ').append(words[j].text)
                end = words[j].end
                j++
            }
            segments += TranscriptSegment(
                (words[i].start * 1000).toLong(),
                (end * 1000).toLong(),
                numbering.getOrPut(speaker) { numbering.size + 1 },
                text.toString().trim()
            )
            i = j
        }
        return segments
    }

    private companion object {
        val dispatcher = Executors.newSingleThreadExecutor { Thread(it, "gigastt-worker") }.asCoroutineDispatcher()
        var engine: Engine? = null
    }
}
