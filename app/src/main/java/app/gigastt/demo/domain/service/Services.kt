package app.gigastt.demo.domain.service

import app.gigastt.demo.domain.model.TranscriptSegment

interface SpeechRecognizer {
    /**
     * Распознаёт аудиофайл и возвращает реплики с таймкодами и номерами говорящих.
     * [onProgress] получает прогресс копирования/подготовки файла в диапазоне 0..1.
     */
    suspend fun transcribe(
        fileUri: String,
        onProgress: (Float) -> Unit = {}
    ): List<TranscriptSegment>
}

interface Summarizer {
    /**
     * Строит резюме по репликам. [onToken] получает очередной фрагмент текста
     * по мере генерации локальной моделью.
     */
    suspend fun summarize(
        segments: List<TranscriptSegment>,
        onToken: suspend (String) -> Unit = {}
    ): String
}
