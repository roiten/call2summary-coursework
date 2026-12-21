package app.gigastt.demo.domain.usecase

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.service.SpeechRecognizer
import app.gigastt.demo.domain.service.Summarizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RecordingProcessorTest {

    private val recordingId = 1L

    @Test
    fun process_successWithAutoSummary_savesTranscriptSummaryAndDoneStatus() = runBlocking {
        val repo = FakeRecordingRepository(recordingId)
        val recognizer = FakeRecognizer(
            segments = listOf(
                TranscriptSegment(0, 1200, 1, "Алло."),
                TranscriptSegment(1300, 2400, 1, "Доехали за 20 минут.")
            )
        )
        val summarizer = FakeSummarizer("ИТОГ:\nДоехали за 20 минут.")
        val processor = RecordingProcessor(repo, recognizer, summarizer)

        val error = processor.process(recordingId, autoSummarize = true)

        assertNull(error)
        assertEquals(RecordingStatus.DONE, repo.get(recordingId)?.status)
        assertEquals(2, repo.getSegments(recordingId).size)
        assertEquals("ИТОГ:\nДоехали за 20 минут.", repo.observeSummary(recordingId).first().text)
        assertEquals(1, recognizer.calls)
        assertEquals(1, summarizer.calls)
        assertTrue(processor.progress.value.isEmpty())
    }

    @Test
    fun process_withoutAutoSummary_savesTranscriptButNotSummary() = runBlocking {
        val repo = FakeRecordingRepository(recordingId)
        val recognizer = FakeRecognizer(
            segments = listOf(TranscriptSegment(0, 1000, 1, "Проверка связи."))
        )
        val summarizer = FakeSummarizer("Не должно вызываться")
        val processor = RecordingProcessor(repo, recognizer, summarizer)

        val error = processor.process(recordingId, autoSummarize = false)

        assertNull(error)
        assertEquals(RecordingStatus.DONE, repo.get(recordingId)?.status)
        assertEquals(1, repo.getSegments(recordingId).size)
        assertEquals("", repo.observeSummary(recordingId).first().text)
        assertEquals(0, summarizer.calls)
    }

    @Test
    fun process_recognitionFailure_marksRecordFailedAndReturnsError() = runBlocking {
        val repo = FakeRecordingRepository(recordingId)
        val recognizer = object : SpeechRecognizer {
            override suspend fun transcribe(fileUri: String, onProgress: (Float) -> Unit): List<TranscriptSegment> {
                throw IOException("Повреждённый файл")
            }
        }
        val processor = RecordingProcessor(repo, recognizer, FakeSummarizer("не используется"))

        val error = processor.process(recordingId, autoSummarize = true)

        assertNotNull(error)
        assertEquals(RecordingStatus.FAILED, repo.get(recordingId)?.status)
        assertTrue(repo.getSegments(recordingId).isEmpty())
        assertTrue(processor.progress.value.isEmpty())
    }

    @Test
    fun process_sameRecordingAlreadyRunning_isIgnoredWithoutSecondRecognition() = runBlocking {
        val repo = FakeRecordingRepository(recordingId)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val recognizer = object : SpeechRecognizer {
            var calls = 0
            override suspend fun transcribe(fileUri: String, onProgress: (Float) -> Unit): List<TranscriptSegment> {
                calls++
                started.complete(Unit)
                release.await()
                return listOf(TranscriptSegment(0, 500, 1, "Готово."))
            }
        }
        val processor = RecordingProcessor(repo, recognizer, FakeSummarizer("summary"))

        val first = async(Dispatchers.Default) {
            processor.process(recordingId, autoSummarize = false)
        }
        started.await()
        val second = withTimeout(2_000) {
            processor.process(recordingId, autoSummarize = false)
        }
        release.complete(Unit)
        val firstResult = first.await()

        assertNull(firstResult)
        assertNull(second)
        assertEquals(1, recognizer.calls)
        assertEquals(RecordingStatus.DONE, repo.get(recordingId)?.status)
    }

    @Test
    fun cancelAndWait_restoresNewStatusWhenNoTranscriptWasSaved() = runBlocking {
        val repo = FakeRecordingRepository(recordingId)
        val started = CompletableDeferred<Unit>()
        val recognizer = object : SpeechRecognizer {
            override suspend fun transcribe(fileUri: String, onProgress: (Float) -> Unit): List<TranscriptSegment> {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        val processor = RecordingProcessor(repo, recognizer, FakeSummarizer("summary"))

        val job = launch(Dispatchers.Default) {
            runCatching { processor.process(recordingId, autoSummarize = false) }
        }
        started.await()
        processor.cancelAndWait(recordingId)
        job.join()

        assertEquals(RecordingStatus.NEW, repo.get(recordingId)?.status)
        assertTrue(repo.getSegments(recordingId).isEmpty())
        assertTrue(processor.progress.value.isEmpty())
    }

    @Test
    fun summarize_savesSummaryAndEmitsStreamingTokens() = runBlocking {
        val repo = FakeRecordingRepository(recordingId)
        repo.save(
            Recording(
                id = recordingId,
                title = "Тест",
                fileUri = "file:///test.m4a",
                date = 1L,
                duration = 1L,
                status = RecordingStatus.DONE
            )
        )
        repo.saveSegments(recordingId, listOf(TranscriptSegment(0, 1000, 1, "Текст")))
        val summarizer = object : Summarizer {
            override suspend fun summarize(
                segments: List<TranscriptSegment>,
                onToken: suspend (String) -> Unit
            ): String {
                onToken("Итого: ")
                onToken("всё хорошо.")
                return "Итого: всё хорошо."
            }
        }
        val processor = RecordingProcessor(repo, FakeRecognizer(emptyList()), summarizer)

        val streamed = ArrayList<String>()
        val collector = launch(Dispatchers.Default) {
            processor.streamingSummaries.collect { map ->
                map[recordingId]?.let { if (it.isNotEmpty()) streamed += it }
            }
        }
        processor.summarize(
            recordingId,
            repo.getSegments(recordingId),
            onToken = {}
        )
        collector.cancel()

        assertEquals("Итого: всё хорошо.", repo.observeSummary(recordingId).first().text)
        assertEquals(RecordingStatus.DONE, repo.get(recordingId)?.status)
        assertTrue(streamed.isNotEmpty())
        assertTrue(processor.streamingSummaries.value[recordingId] == null)
    }

    private class FakeRecognizer(
        private val segments: List<TranscriptSegment>,
        private val error: Throwable? = null
    ) : SpeechRecognizer {
        var calls = 0
        override suspend fun transcribe(
            fileUri: String,
            onProgress: (Float) -> Unit
        ): List<TranscriptSegment> {
            calls++
            error?.let { throw it }
            onProgress(1f)
            return segments
        }
    }

    private class FakeSummarizer(private val summary: String) : Summarizer {
        var calls = 0
        override suspend fun summarize(
            segments: List<TranscriptSegment>,
            onToken: suspend (String) -> Unit
        ): String {
            calls++
            onToken(summary)
            return summary
        }
    }

    private class FakeRecordingRepository(initialId: Long) : RecordingRepository {
        private val records = LinkedHashMap<Long, Recording>()
        private val segments = LinkedHashMap<Long, List<TranscriptSegment>>()
        private val summaries = LinkedHashMap<Long, Summary>()
        private val recordsFlow = MutableStateFlow<List<Recording>>(emptyList())

        init {
            records[initialId] = Recording(
                id = initialId,
                title = "Тестовая запись",
                fileUri = "file:///test.m4a",
                date = 1L,
                duration = 0L,
                status = RecordingStatus.NEW
            )
            recordsFlow.value = records.values.toList()
        }

        override fun observeAll(): Flow<List<Recording>> = recordsFlow
        override fun observeOne(id: Long): Flow<Recording?> = MutableStateFlow(records[id])
        override fun observeSegments(recordingId: Long): Flow<List<TranscriptSegment>> =
            MutableStateFlow(segments[recordingId].orEmpty())
        override fun observeSummary(recordingId: Long): Flow<Summary> =
            MutableStateFlow(summaries[recordingId] ?: Summary(""))

        override suspend fun get(id: Long): Recording? = records[id]
        override suspend fun getSegments(recordingId: Long): List<TranscriptSegment> =
            segments[recordingId].orEmpty()
        override suspend fun findByUri(uri: String): Recording? =
            records.values.firstOrNull { it.fileUri == uri }

        override suspend fun save(recording: Recording): Long {
            val id = if (recording.id == 0L) (records.keys.maxOrNull() ?: 0L) + 1 else recording.id
            records[id] = recording.copy(id = id)
            recordsFlow.value = records.values.toList()
            return id
        }

        override suspend fun setFavourite(id: Long, value: Boolean) {
            records[id]?.let { records[id] = it.copy(isFavourite = value) }
        }

        override suspend fun setStatus(id: Long, status: Int) {
            records[id]?.let { records[id] = it.copy(status = status) }
            recordsFlow.value = records.values.toList()
        }

        override suspend fun updateDuration(id: Long, durationMs: Long) {
            records[id]?.let { records[id] = it.copy(duration = durationMs) }
        }

        override suspend fun hasSegments(id: Long): Boolean = segments[id].orEmpty().isNotEmpty()

        override suspend fun saveSegments(recordingId: Long, segments: List<TranscriptSegment>) {
            this.segments[recordingId] = segments
        }

        override suspend fun saveSummary(recordingId: Long, text: String) {
            summaries[recordingId] = Summary(text)
        }

        override suspend fun deleteSummary(recordingId: Long) {
            summaries.remove(recordingId)
        }

        override suspend fun delete(id: Long) {
            records.remove(id)
            segments.remove(id)
            summaries.remove(id)
            recordsFlow.value = records.values.toList()
        }

        override suspend fun resetProcessing() {
            records.replaceAll { _, r -> r.copy(status = RecordingStatus.NEW) }
        }

        override suspend fun clearResults(recordingId: Long) {
            segments.remove(recordingId)
            summaries.remove(recordingId)
            records[recordingId]?.let { records[recordingId] = it.copy(status = RecordingStatus.NEW) }
        }

        override suspend fun clearResults() {
            segments.clear()
            summaries.clear()
            records.replaceAll { _, r -> r.copy(status = RecordingStatus.NEW) }
        }
    }
}
