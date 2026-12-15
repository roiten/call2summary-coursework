package app.gigastt.demo

import app.gigastt.demo.domain.model.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingsTest {
    @Test
    fun audioMimeIsAcceptedWithoutKnownExtension() {
        assertTrue(isAudioFile("recording", "audio/mpeg"))
        assertTrue(isAudioFile("recording.data", " AUDIO/FLAC; charset=binary "))
        assertTrue(isAudioFile("voice", "application/ogg"))
        assertTrue(isAudioFile("browser", "video/webm"))
    }

    @Test
    fun supportedExtensionsAreCaseInsensitiveAndWorkWithoutAudioMime() {
        val extensions = listOf("wav", "wave", "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "webm", "mka")
        for (extension in extensions) {
            assertTrue(extension, isAudioFile("recording.${extension.uppercase()}", "application/octet-stream"))
            assertTrue(extension, isAudioFile("recording.$extension", null))
        }
    }

    @Test
    fun directoriesAreRejectedEvenWithAudioExtensions() {
        assertFalse(isAudioFile("folder.mp3", "vnd.android.document/directory"))
        assertFalse(isAudioFile("folder.WAV", "VND.ANDROID.DOCUMENT/DIRECTORY"))
    }

    @Test
    fun unrelatedFilesAndVideosAreRejected() {
        assertFalse(isAudioFile("notes.txt", "text/plain"))
        assertFalse(isAudioFile("movie.mp4", "video/mp4"))
        assertFalse(isAudioFile("mp3", null))
        assertFalse(isAudioFile("recording.mp3.txt", null))
        assertFalse(isAudioFile("recording.", null))
    }

    @Test
    fun filesAreFilteredAndSortedNewestFirstThenByName() {
        val documents = listOf(
            document("old", "a.wav", 1),
            document("z", "z.wav", 10),
            document("b", "b.wav", 10),
            document("a", "A.wav", 10),
            document("new", "new.wav", 20),
            document("unknown", "unknown.wav", 0),
            document("dir", "directory.wav", 50, "vnd.android.document/directory"),
            document("text", "notes.txt", 100, "text/plain")
        )
        assertEquals(
            listOf("new", "a", "b", "z", "old", "unknown"),
            sortedAudioDocuments(documents).map { it.documentId }
        )
    }

    @Test
    fun sameDatesAndNamesHaveStableCaseAndDocumentIdTies() {
        val documents = listOf(
            document("c", "a.wav", 1),
            document("b", "a.wav", 1),
            document("a", "A.wav", 1)
        )
        val expected = listOf("a", "b", "c")
        assertEquals(expected, sortedAudioDocuments(documents).map { it.documentId })
        assertEquals(expected, sortedAudioDocuments(documents.reversed()).map { it.documentId })
    }

    @Test
    fun sortingPreservesRecordingMetadata() {
        val document = AudioDocument("id", "voice.wav", "audio/wav", 123L, 456L)
        assertEquals(listOf(document), sortedAudioDocuments(listOf(document)))
        assertTrue(sortedAudioDocuments(emptyList()).isEmpty())
    }

    @Test
    fun emptyTranscriptHasNoSegments() {
        assertTrue(groupTranscriptSegments(emptyList()).isEmpty())
    }

    @Test
    fun completelyUnlabeledTranscriptRemainsOneUnlabeledSegment() {
        val words = listOf(word("Привет", 2.0, null), word("мир", 8.0, null))
        assertEquals(
            listOf(TranscriptSegment(speakerNumber = null, startMs = 2000, endMs = 8500, text = "Привет мир")),
            groupTranscriptSegments(words)
        )
    }

    @Test
    fun aSingleWordKeepsItsTimingAndGetsSpeakerNumberOne() {
        assertEquals(
            listOf(TranscriptSegment(speakerNumber = 1, startMs = 3000, endMs = 3500, text = "Слово")),
            groupTranscriptSegments(listOf(word("Слово", 3.0, 99u)))
        )
    }

    @Test
    fun oneSpeakerMergesAdjacentWords() {
        assertEquals(
            listOf(TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 1500, text = "Раз два три")),
            groupTranscriptSegments(
                listOf(word("Раз", 0.0, 5u), word("два", 0.5, 5u), word("три", 1.0, 5u))
            )
        )
    }

    @Test
    fun isolatedSpeakerSwitchIsSmoothed() {
        assertEquals(
            listOf(TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 1500, text = "Раз два три")),
            groupTranscriptSegments(
                listOf(word("Раз", 0.0, 5u), word("два", 0.5, 8u), word("три", 1.0, 5u))
            )
        )
    }

    @Test
    fun labelsExtendToLeadingMiddleAndTrailingUnlabeledWords() {
        assertEquals(
            listOf(TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 2500, text = "a b c d e")),
            groupTranscriptSegments(
                listOf(
                    word("a", 0.0, null), word("b", 0.5, 7u), word("c", 1.0, null),
                    word("d", 1.5, 7u), word("e", 2.0, null)
                )
            )
        )
    }

    @Test
    fun unlabeledWordsFollowThePreviousSpeakerAcrossARealSwitch() {
        assertEquals(
            listOf(
                TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 1500, text = "a b c"),
                TranscriptSegment(speakerNumber = 2, startMs = 1500, endMs = 2500, text = "d e")
            ),
            groupTranscriptSegments(
                listOf(
                    word("a", 0.0, 4u), word("b", 0.5, 4u), word("c", 1.0, null),
                    word("d", 1.5, 9u), word("e", 2.0, 9u)
                )
            )
        )
    }

    @Test
    fun realSpeakerChangesArePreservedAndNumbersFollowFirstAppearance() {
        assertEquals(
            listOf(
                TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 1000, text = "a b"),
                TranscriptSegment(speakerNumber = 2, startMs = 1000, endMs = 2000, text = "c d"),
                TranscriptSegment(speakerNumber = 1, startMs = 2000, endMs = 3000, text = "e f")
            ),
            groupTranscriptSegments(
                listOf(
                    word("a", 0.0, 9u), word("b", 0.5, 9u),
                    word("c", 1.0, 2u), word("d", 1.5, 2u),
                    word("e", 2.0, 9u), word("f", 2.5, 9u)
                )
            )
        )
    }

    @Test
    fun gapsOfOneSecondOrMoreSplitSegmentsWithoutRenumberingSpeaker() {
        assertEquals(
            listOf(
                TranscriptSegment(speakerNumber = 1, startMs = 0, endMs = 500, text = "a"),
                TranscriptSegment(speakerNumber = 1, startMs = 1500, endMs = 3499, text = "b c"),
                TranscriptSegment(speakerNumber = 1, startMs = 5000, endMs = 5500, text = "d")
            ),
            groupTranscriptSegments(
                listOf(
                    word("a", 0.0, 3u), word("b", 1.5, 3u),
                    word("c", 2.999, 3u), word("d", 5.0, 3u)
                )
            )
        )
    }

    @Test
    fun playbackTimeHandlesZeroNegativeAndLongRecordings() {
        assertEquals("00:00", formatPlaybackTime(0))
        assertEquals("00:00", formatPlaybackTime(-1000))
        assertEquals("01:05", formatPlaybackTime(65_999))
        assertEquals("1:00:01", formatPlaybackTime(3_601_000))
        assertEquals("Дата неизвестна", recordingDate(0))
    }

    private fun document(id: String, name: String, modifiedAt: Long, mime: String? = "audio/wav") =
        AudioDocument(id, name, mime, modifiedAt, 100L)

    private fun word(text: String, start: Double, speaker: UInt?) =
        TranscriptWord(text, start, start + 0.5, speaker)
}
