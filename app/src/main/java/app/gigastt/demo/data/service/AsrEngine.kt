package app.gigastt.demo.data.service

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import app.gigastt.demo.ModelStore
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.service.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import uniffi.gigastt_uniffi.Engine
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Локальное распознавание речи через gigastt (GigaAM v3 + WeSpeaker, ONNX Runtime).
 * Нативные вызовы сериализуются на одном выделенном потоке.
 */
class AsrEngine(private val context: Context) : SpeechRecognizer {

    private val engine: Engine
        get() = engineRef ?: synchronized(this) {
            engineRef ?: run {
                ensureNativeLoaded()
                Engine(ModelStore.dir(context).absolutePath).also { engineRef = it }
            }
        }

    override suspend fun transcribe(
        fileUri: String,
        onProgress: (Float) -> Unit
    ): List<TranscriptSegment> = withContext(dispatcher) {
        coroutineContext.ensureActive()
        val uri = Uri.parse(fileUri)
        val temp = File.createTempFile("recording-", "." + extensionFor(uri), context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Не удалось открыть аудиофайл. Проверьте доступ к папке.")
            input.use { source ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    val total = contentSize(uri)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = source.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            coroutineContext.ensureActive()
            onProgress(-1f)
            val transcript = engine.transcribeFile(temp.absolutePath)
            coroutineContext.ensureActive()
            val words = transcript.words.map {
                Word(text = it.text, start = it.startS, end = it.endS, speaker = it.speaker)
            }
            groupWords(words)
        } catch (error: Throwable) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            throw error
        } finally {
            temp.delete()
        }
    }

    private fun contentSize(uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    private fun extensionFor(uri: Uri): String {
        val fromName = uri.lastPathSegment?.substringAfterLast('.', "") ?: ""
        if (fromName.length in 1..10 && fromName.all { it.isLetterOrDigit() }) return fromName
        val mime = context.contentResolver.getType(uri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
    }

    internal fun groupWords(words: List<Word>): List<TranscriptSegment> {
        if (words.isEmpty()) return emptyList()
        if (words.none { it.speaker != null }) {
            return listOf(
                TranscriptSegment(
                    startMs = (words.first().start * 1000).toLong(),
                    endMs = (words.last().end * 1000).toLong(),
                    speaker = 0,
                    text = words.joinToString(" ") { it.text }.trim()
                )
            )
        }
        val speakers = words.map { it.speaker }.toMutableList()
        var last = speakers.firstOrNull { it != null }
        for (i in speakers.indices) {
            if (speakers[i] == null) {
                speakers[i] = last
            } else {
                last = speakers[i]
            }
        }
        val ids = LinkedHashMap<UInt, Int>()
        val result = ArrayList<TranscriptSegment>()
        var i = 0
        while (i < words.size) {
            val speaker = speakers[i]
                ?: throw IllegalStateException("Не удалось определить говорящего.")
            var end = words[i].end
            val text = StringBuilder(words[i].text)
            var j = i + 1
            while (j < words.size && speakers[j] == speaker && words[j].start - end < 1.0) {
                text.append(' ').append(words[j].text)
                end = words[j].end
                j++
            }
            val speakerId = ids.getOrPut(speaker) { ids.size + 1 }
            result += TranscriptSegment(
                startMs = (words[i].start * 1000).toLong(),
                endMs = (end * 1000).toLong(),
                speaker = speakerId,
                text = text.toString().trim()
            )
            i = j
        }
        return result
    }

    internal data class Word(
        val text: String,
        val start: Double,
        val end: Double,
        val speaker: UInt?
    )

    companion object {
        @Volatile
        private var engineRef: Engine? = null

        @Volatile
        private var nativeLoaded: Boolean = false

        private val dispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "gigastt-worker")
        }.asCoroutineDispatcher()

        /**
         * Явно загружаем libonnxruntime до libgigastt_uniffi: на части прошивок
         * Android JNA/dlopen не находит DT_NEEDED-зависимость по одному имени.
         */
        @Synchronized
        private fun ensureNativeLoaded() {
            if (nativeLoaded) return
            System.loadLibrary("onnxruntime")
            System.loadLibrary("gigastt_uniffi")
            nativeLoaded = true
        }
    }
}
