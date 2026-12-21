package app.gigastt.demo

import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.gigastt.demo.background.ProcessingScheduler
import app.gigastt.demo.data.processing.ProcessingStateStore
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.usecase.ProcessingStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackgroundProcessingInstrumentedTest {

    private val instrumentation: Instrumentation
        get() = InstrumentationRegistry.getInstrumentation()
    private val app: App
        get() = instrumentation.targetContext.applicationContext as App

    @Test
    fun realAudio_processesInWorkManagerQueueAndProducesTranscriptAndSummary() = runBlocking {
        val container = app.container
        assertTrue(
            "Для теста нужны скачанные модели распознавания (files/gigastt_models)",
            container.downloader.speechReady()
        )
        assertTrue(
            "Для теста нужна скачанная GGUF-модель резюмирования",
            container.downloader.llmReady()
        )

        val audioFile = File(app.filesDir, "background_test_call.m4a")
        instrumentation.context.assets.open("call.m4a").use { input ->
            audioFile.outputStream().use { output -> input.copyTo(output) }
        }
        val audioUri = Uri.fromFile(audioFile).toString()
        // Чистим возможный хвост упавшего предыдущего запуска с тем же URI.
        WorkManager.getInstance(app)
            .cancelUniqueWork(ProcessingScheduler.QUEUE_NAME)
            .result
            .get()
        container.recordings.findByUri(audioUri)?.let { old ->
            container.recordings.delete(old.id)
            container.settings.clearSpeakerNames(old.id)
        }

        val settings = container.settings
        val original = settings.current()
        var recordingId = -1L
        try {
            settings.setConsent(true)
            settings.setAutoSummary(true)
            settings.setAutoTranscribe(true)
            val enabledAt = settings.current().autoTranscribeEnabledAt
            assertTrue("Момент включения автотранскрибации должен быть установлен", enabledAt > 0L)

            val recording = Recording(
                id = 0L,
                title = "Фоновый тест",
                fileUri = audioUri,
                date = maxOf(System.currentTimeMillis(), enabledAt) + 1_000L,
                duration = 0L,
                status = RecordingStatus.NEW
            )
            recordingId = container.recordings.save(recording)
            val saved = container.recordings.get(recordingId)
                ?: error("Не удалось сохранить тестовую запись")

            val startedAt = SystemClock.elapsedRealtime()
            // Автоматическая ветка: постановка в общую уникальную очередь WorkManager.
            container.processingScheduler.enqueueNewRecordings(listOf(saved))

            var lastStage: ProcessingStage? = null
            var lastPercent: Int? = null
            var terminal: Recording? = null
            val transcribePercents = ArrayList<Int>()
            val summaryPercents = ArrayList<Int>()
            var sawProcessingNotification = false
            var sawDeterminateNotification = false
            val notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            while (SystemClock.elapsedRealtime() - startedAt < TEST_TIMEOUT_MS) {
                val current = container.recordings.get(recordingId)
                if (current == null) break
                val progress = container.processor.progress.value[recordingId]
                if (progress?.stage != lastStage || progress?.percent != lastPercent) {
                    lastStage = progress?.stage
                    lastPercent = progress?.percent
                    Log.i(TAG, "progress stage=$lastStage percent=$lastPercent status=${current.status}")
                }
                if (progress?.percent != null) {
                    when (progress.stage) {
                        ProcessingStage.Transcribing -> transcribePercents += progress.percent
                        ProcessingStage.Summarizing -> summaryPercents += progress.percent
                    }
                }
                val activeProcessing = notificationManager.activeNotifications?.firstOrNull {
                    it.id in PROCESSING_NOTIFICATION_RANGE
                }
                if (activeProcessing != null) {
                    sawProcessingNotification = true
                    val max = activeProcessing.notification.extras
                        .getInt(Notification.EXTRA_PROGRESS_MAX, 0)
                    if (max == 100) sawDeterminateNotification = true
                }
                if (current.status == RecordingStatus.DONE || current.status == RecordingStatus.FAILED) {
                    terminal = current
                    break
                }
                delay(1_000)
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            Log.i(TAG, "processing finished in ${elapsedMs} ms, status=${terminal?.status}")
            Log.i(TAG, "PROGRESS transcribe=${transcribePercents.joinToString()}")
            Log.i(TAG, "PROGRESS summary=${summaryPercents.joinToString()}")
            Log.i(TAG, "NOTIFICATIONS active=$sawProcessingNotification determinate=$sawDeterminateNotification")

            assertEquals(
                "Фоновая обработка не завершилась за ${TEST_TIMEOUT_MS / 1000} с",
                RecordingStatus.DONE,
                terminal?.status
            )

            val segments = container.recordings.getSegments(recordingId)
            val transcript = segments.joinToString("\n") { it.text }.trim()
            val summary = container.recordings.observeSummary(recordingId).first().text.trim()
            val referenceTranscript = readAsset("reference_transcribe.txt")
            val cer = cer(normalize(transcript), normalize(referenceTranscript))
            val summarySections = listOf("итог", "договор", "задач", "вопрос")
                .associateWith { summary.lowercase().contains(it) }

            val distinctSpeakers = segments.map { it.speaker }.distinct()
            Log.i(TAG, "SEGMENTS:\n" + segments.joinToString("\n") {
                "speaker=${it.speaker} [${it.startMs}-${it.endMs}] ${it.text}"
            })
            Log.i(TAG, "TRANSCRIPT:\n$transcript")
            Log.i(TAG, "SUMMARY:\n$summary")
            Log.i(TAG, "METRICS elapsedMs=$elapsedMs segments=${segments.size} " +
                "speakers=$distinctSpeakers transcriptChars=${transcript.length} " +
                "cer=${"%.3f".format(cer)} summaryChars=${summary.length} " +
                "sections=$summarySections")

            assertFalse("Транскрипция пустая", transcript.isBlank())
            assertTrue("Слишком мало реплик: ${segments.size}", segments.size >= 1)
            assertTrue(
                "Встроенная диаризация не разделила реплики на двух собеседников: $distinctSpeakers",
                distinctSpeakers.size >= 2
            )
            assertTrue(
                "В транскрипции нет ключевых слов разговора",
                listOf("20", "30", "снег", "дорог", "доехал").any {
                    normalize(transcript).contains(it)
                }
            )
            assertTrue(
                "CER относительно эталонного текста слишком высокий: $cer",
                cer < 0.15
            )
            assertTrue("Резюме пустое", summary.isNotBlank())
            assertTrue("Резюме слишком короткое: ${summary.length}", summary.length >= 80)
            assertTrue(
                "В резюме нет всех ожидаемых разделов: $summarySections",
                summarySections.values.all { it }
            )
            assertTrue(
                "В резюме не отражён факт снега/плохой дороги или времени в пути",
                (summary.lowercase().contains("снег") ||
                    summary.lowercase().contains("дорог") ||
                    summary.lowercase().contains("20") ||
                    summary.lowercase().contains("30"))
            )
            assertTrue(
                "Не зафиксирован прогресс расшифровки",
                transcribePercents.isNotEmpty() && transcribePercents.max() > 10
            )
            assertTrue(
                "Проценты расшифровки должны быть неубывающими: $transcribePercents",
                transcribePercents.zipWithNext().all { (a, b) -> b >= a }
            )
            assertTrue(
                "Не зафиксирован прогресс резюмирования",
                summaryPercents.isNotEmpty() && summaryPercents.max() > 0
            )
            assertTrue(
                "Проценты резюмирования должны быть неубывающими: $summaryPercents",
                summaryPercents.zipWithNext().all { (a, b) -> b >= a }
            )
            assertTrue("Не найдена foreground-карточка обработки", sawProcessingNotification)
            assertTrue("Прогресс в карточке не стал определённым (0..100)", sawDeterminateNotification)
        } finally {
            if (recordingId > 0L) {
                runCatching {
                    container.processingScheduler.cancelForRecording(recordingId)
                    container.recordings.delete(recordingId)
                    settings.clearSpeakerNames(recordingId)
                }
            }
            audioFile.delete()
            if (original.consentAccepted != settings.current().consentAccepted) {
                settings.setConsent(original.consentAccepted)
            }
            if (original.autoSummary != settings.current().autoSummary) {
                settings.setAutoSummary(original.autoSummary)
            }
            if (original.autoTranscribe != settings.current().autoTranscribe) {
                settings.setAutoTranscribe(original.autoTranscribe)
            }
        }
    }

    @Test
    fun workManagerQueue_executesMultipleRecordingsSequentially() = runBlocking {
        val container = app.container
        assertTrue("Нужны модели распознавания", container.downloader.speechReady())

        val file1 = File(app.filesDir, "background_queue_1.m4a")
        val file2 = File(app.filesDir, "background_queue_2.m4a")
        listOf(file1, file2).forEach { file ->
            instrumentation.context.assets.open("call.m4a").use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val uri1 = Uri.fromFile(file1).toString()
        val uri2 = Uri.fromFile(file2).toString()
        val workManager = WorkManager.getInstance(app)
        workManager.cancelUniqueWork(ProcessingScheduler.QUEUE_NAME).result.get()
        listOf(uri1, uri2).forEach { uri ->
            container.recordings.findByUri(uri)?.let { old ->
                container.recordings.delete(old.id)
                container.settings.clearSpeakerNames(old.id)
            }
        }

        val settings = container.settings
        val original = settings.current()
        val ids = ArrayList<Long>()
        try {
            settings.setConsent(true)
            settings.setAutoSummary(false)
            settings.setAutoTranscribe(true)
            val enabledAt = settings.current().autoTranscribeEnabledAt
            val baseDate = maxOf(System.currentTimeMillis(), enabledAt) + 2_000L
            val records = listOf(
                Recording(0L, "Фоновый тест очереди 1", uri1, baseDate, 0L, status = RecordingStatus.NEW),
                Recording(0L, "Фоновый тест очереди 2", uri2, baseDate + 1L, 0L, status = RecordingStatus.NEW)
            )
            val saved = records.map { container.recordings.save(it) }
            ids += saved
            val toEnqueue = saved.mapNotNull { container.recordings.get(it) }
            assertEquals(2, toEnqueue.size)

            val startedAt = SystemClock.elapsedRealtime()
            container.processingScheduler.enqueueNewRecordings(toEnqueue)

            var maxRunning = 0
            var terminalCount = 0
            while (SystemClock.elapsedRealtime() - startedAt < QUEUE_TIMEOUT_MS) {
                val states = workManager
                    .getWorkInfosForUniqueWork(ProcessingScheduler.QUEUE_NAME)
                    .get()
                    .filter { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
                maxRunning = maxOf(maxRunning, states.count { it.state == WorkInfo.State.RUNNING })
                val current = ids.map { container.recordings.get(it) }
                terminalCount = current.count {
                    it?.status == RecordingStatus.DONE || it?.status == RecordingStatus.FAILED
                }
                if (terminalCount == ids.size) break
                delay(500)
            }
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            Log.i(TAG, "QUEUE METRICS elapsedMs=$elapsedMs maxRunning=$maxRunning terminal=$terminalCount")
            assertEquals("Не все задачи очереди завершились", ids.size, terminalCount)
            assertTrue("WorkManager выполнял больше одной задачи одновременно: $maxRunning", maxRunning <= 1)
            ids.forEach { id ->
                val rec = container.recordings.get(id)
                assertEquals("Запись $id не завершена успешно", RecordingStatus.DONE, rec?.status)
                assertTrue(
                    "Для записи $id не сохранена транскрипция",
                    container.recordings.getSegments(id).isNotEmpty()
                )
            }
        } finally {
            workManager.cancelUniqueWork(ProcessingScheduler.QUEUE_NAME).result.get()
            ids.forEach { id ->
                runCatching {
                    container.processingScheduler.cancelForRecording(id)
                    container.recordings.delete(id)
                    settings.clearSpeakerNames(id)
                }
            }
            file1.delete()
            file2.delete()
            if (original.consentAccepted != settings.current().consentAccepted) {
                settings.setConsent(original.consentAccepted)
            }
            if (original.autoSummary != settings.current().autoSummary) {
                settings.setAutoSummary(original.autoSummary)
            }
            if (original.autoTranscribe != settings.current().autoTranscribe) {
                settings.setAutoTranscribe(original.autoTranscribe)
            }
        }
    }

    @Test
    fun processingStateStore_cancelsOnlyEarlierRequests() = runBlocking {
        val store = ProcessingStateStore(app)
        val id = 987_654_321L
        val beforeCancel = store.nextRequestTimestamp()
        store.markCancelled(id)
        val afterCancel = store.nextRequestTimestamp()

        assertTrue(store.isCancelled(id, beforeCancel))
        assertFalse(store.isCancelled(id, afterCancel))
        assertFalse(store.isCancelled(id + 1, beforeCancel))
    }

    private fun readAsset(name: String): String =
        instrumentation.context.assets.open(name).bufferedReader().use { it.readText() }

    private fun normalize(text: String): String =
        text.lowercase().replace(Regex("[^а-яёa-z0-9]+"), " ").trim()

    private fun cer(hypothesis: String, reference: String): Double {
        if (reference.isEmpty()) return if (hypothesis.isEmpty()) 0.0 else 1.0
        val prev = IntArray(reference.length + 1) { it }
        val cur = IntArray(reference.length + 1)
        for (i in 1..hypothesis.length) {
            cur[0] = i
            for (j in 1..reference.length) {
                val cost = if (hypothesis[i - 1] == reference[j - 1]) 0 else 1
                cur[j] = minOf(
                    cur[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            System.arraycopy(cur, 0, prev, 0, prev.size)
        }
        return prev[reference.length].toDouble() / reference.length.toDouble()
    }

    private companion object {
        const val TAG = "BgProcessingTest"
        const val TEST_TIMEOUT_MS = 8 * 60 * 1000L
        const val QUEUE_TIMEOUT_MS = 4 * 60 * 1000L
        val PROCESSING_NOTIFICATION_RANGE = 2000..2999
    }
}
