package app.gigastt.demo.data.service

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import app.gigastt.demo.ModelStore
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.service.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.gigastt_uniffi.Engine
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.math.exp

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
                            val copyFraction = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            onProgress(copyFraction * COPY_PROGRESS_SHARE)
                        }
                    }
                }
            }
            coroutineContext.ensureActive()
            onProgress(COPY_PROGRESS_SHARE)
            val durationMs = readDurationMs(temp)
            val estimatedTotalMs = durationMs
                .takeIf { it > 0L }
                ?.let { (it * 0.55f).toLong().coerceAtLeast(MIN_ESTIMATED_MS) }
                ?: DEFAULT_ESTIMATED_MS
            val startedAt = SystemClock.elapsedRealtime()
            val transcript = coroutineScope {
                val ticker = launch(Dispatchers.Default) {
                    while (isActive) {
                        val elapsed = SystemClock.elapsedRealtime() - startedAt
                        val fraction = (1.0 - exp(-elapsed.toDouble() / estimatedTotalMs.toDouble()))
                            .coerceIn(0.0, 1.0)
                        val estimate = COPY_PROGRESS_SHARE +
                            (ESTIMATED_PROGRESS_CEILING - COPY_PROGRESS_SHARE) * fraction.toFloat()
                        onProgress(estimate)
                        delay(PROGRESS_TICK_MS)
                    }
                }
                try {
                    engine.transcribeFileWithDiarization(
                        path = temp.absolutePath,
                        diarization = true
                    )
                } finally {
                    ticker.cancel()
                }
            }
            coroutineContext.ensureActive()
            onProgress(1f)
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

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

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
        private const val COPY_PROGRESS_SHARE = 0.10f
        private const val ESTIMATED_PROGRESS_CEILING = 0.95f
        private const val PROGRESS_TICK_MS = 350L
        private const val MIN_ESTIMATED_MS = 1_500L
        private const val DEFAULT_ESTIMATED_MS = 15_000L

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
