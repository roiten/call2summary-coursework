package app.gigastt.demo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.gigastt.demo.data.local.GigaSttDatabase
import app.gigastt.demo.data.repository.RoomRecordingRepository
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.model.Transcription
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Тесты слоя данных: схема из ER-диаграммы, каскады, транзакционная запись
 * расшифровки и реактивные запросы.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RoomRecordingRepositoryTest {

    private lateinit var database: GigaSttDatabase
    private lateinit var repository: RoomRecordingRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GigaSttDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomRecordingRepository(database)
    }

    @After
    fun tearDown() = database.close()

    private fun recording(uri: String, title: String = "Запись") = Recording(
        title = title,
        fileUri = uri,
        dateTime = 1_700_000_000_000
    )

    private fun segments() = listOf(
        TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 1000, text = "Привет"),
        TranscriptSegment(speakerNumber = 2, startMs = 1000, endMs = 2000, text = "Здравствуйте")
    )

    @Test
    fun upsertScannedRegistersOncePerUri() = runTest {
        val first = repository.upsertScanned(recording("content://call/1"))
        assertTrue("id должен быть присвоен БД", first.id > 0)

        val again = repository.upsertScanned(recording("content://call/1"))
        assertEquals("повторный скан не создаёт дубль", first.id, again.id)
        assertEquals(1, repository.observeRecordings().first().size)
    }

    @Test
    fun upsertScannedRefreshesFileMetadataButKeepsStatus() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1", "old.wav"))
        repository.updateStatus(saved.id, Recording.RecordingStatus.Done)

        repository.upsertScanned(
            recording("content://call/1", "new.wav").copy(sizeBytes = 2048)
        )

        val reloaded = repository.findByUri("content://call/1")!!
        assertEquals("new.wav", reloaded.title)
        assertEquals(2048L, reloaded.sizeBytes)
        assertEquals(
            "статус обработки не сбрасывается пересканированием",
            Recording.RecordingStatus.Done,
            reloaded.status
        )
    }

    @Test
    fun recordingsAreOrderedNewestFirst() = runTest {
        repository.upsertScanned(recording("content://call/old").copy(dateTime = 100))
        repository.upsertScanned(recording("content://call/new").copy(dateTime = 200))

        assertEquals(
            listOf("content://call/new", "content://call/old"),
            repository.observeRecordings().first().map { it.fileUri }
        )
    }

    @Test
    fun saveTranscriptionLinksSegmentsToSpeakers() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1"))
        repository.saveTranscription(
            recordingId = saved.id,
            segments = segments(),
            durationMs = 2000,
            speakerCodes = mapOf(1 to "S1", 2 to "S2")
        )

        val details = repository.observeDetails(saved.id).first()
        val transcription = details.transcription as Transcription.Ready
        assertEquals(2000L, transcription.durationMs)
        assertEquals(2, transcription.segments.size)
        assertEquals(listOf(1, 2), transcription.segments.map { it.speakerNumber })
        assertEquals(listOf("Привет", "Здравствуйте"), transcription.segments.map { it.text })
        // Длительность подтянута в CALL_RECORD.
        assertEquals(2000L, details.recording.duration)
    }

    @Test
    fun repeatedTranscriptionReplacesSegmentsAndReusesSpeakers() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1"))
        repository.saveTranscription(saved.id, segments(), 2000, mapOf(1 to "S1", 2 to "S2"))
        repository.saveTranscription(
            saved.id,
            listOf(TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 500, text = "Новый текст")),
            500,
            mapOf(1 to "S1")
        )

        val details = repository.observeDetails(saved.id).first()
        val transcription = details.transcription as Transcription.Ready
        assertEquals("старые сегменты удалены", 1, transcription.segments.size)
        assertEquals("Новый текст", transcription.segments.single().text)
        assertEquals(1, transcription.segments.single().speakerNumber)
        assertEquals(
            "спикер переиспользован, а не задублирован",
            2,
            database.transcriptionDao().speakers(saved.id).size
        )
    }

    @Test
    fun deletingRecordingCascadesTranscriptionSpeakersAndSummary() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1"))
        repository.saveTranscription(saved.id, segments(), 2000, mapOf(1 to "S1", 2 to "S2"))
        repository.saveSummary(saved.id, Summary("Краткое содержание"))

        repository.delete(saved.id)

        assertNull(repository.findByUri("content://call/1"))
        assertNull(database.transcriptionDao().findByCallId(saved.id))
        assertTrue(database.transcriptionDao().speakers(saved.id).isEmpty())
        assertNull(database.summaryDao().findByCallId(saved.id))
        assertTrue(repository.observeRecordings().first().isEmpty())
    }

    @Test
    fun summaryIsSinglePerRecordingAndUpdatedInPlace() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1"))
        repository.saveSummary(saved.id, Summary("Черновик"))
        repository.saveSummary(saved.id, Summary("Итог"))

        assertEquals("Итог", repository.observeDetails(saved.id).first().summary?.text)
    }

    @Test
    fun emptyRecordingDetailsHaveNoTranscription() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1"))
        val details = repository.observeDetails(saved.id).first()

        assertTrue(details.transcription is Transcription.Absent)
        assertNull(details.summary)
        assertNotNull(details.recording)
    }

    @Test
    fun favouriteFlagAndStatusArePersisted() = runTest {
        val saved = repository.upsertScanned(recording("content://call/1"))
        repository.setFavourite(saved.id, true)
        repository.updateStatus(saved.id, Recording.RecordingStatus.Transcribed)

        val reloaded = repository.findByUri("content://call/1")!!
        assertTrue(reloaded.isFavourite)
        assertEquals(Recording.RecordingStatus.Transcribed, reloaded.status)
    }
}
