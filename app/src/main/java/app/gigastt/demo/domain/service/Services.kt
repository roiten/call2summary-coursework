package app.gigastt.demo.domain.service

import app.gigastt.demo.domain.model.TranscriptSegment

/** Распознавание речи с разделением по собеседникам. */
interface SpeechRecognizer {
    suspend fun transcribe(fileUri: String): List<TranscriptSegment>
}

/** Краткое содержание разговора. */
interface Summarizer {
    /** [onToken] вызывается по каждому токену для стриминга в UI; по умолчанию — нет. */
    suspend fun summarize(
        segments: List<TranscriptSegment>,
        onToken: suspend (String) -> Unit = {}
    ): String
}
