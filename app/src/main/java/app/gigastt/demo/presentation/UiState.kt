package app.gigastt.demo.presentation

import android.net.Uri
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.domain.usecase.ProcessingProgress
import app.gigastt.demo.domain.usecase.ProcessingStage

enum class MainTab {
    Recordings,
    Favourites,
    Settings
}

data class ListUiState(
    val initialized: Boolean = false,
    val recordings: List<Recording> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val folderUri: Uri? = null,
    val folderName: String = "",
    val folderFileCount: Int = 0,
    val consent: Boolean = false,
    val autoTranscribe: Boolean = true,
    val autoSummary: Boolean = true,
    val speechReady: Boolean = false,
    val llmReady: Boolean = false,
    val modelsReady: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: String = "",
    val downloadError: String? = null,
    val speechProgress: Float? = null,
    val llmProgress: Float? = null,
    val overallProgress: Float? = null,
    val llmSizeMb: Long = 2263L,
    val speechSizeMb: Long = 337L,
    val progress: Map<Long, ProcessingProgress> = emptyMap(),
    val storageBytes: Long = 0L,
    val folderLoading: Boolean = false,
    val folderError: String? = null,
    val activeDownloadJob: Boolean = false
) {
    val favouriteRecordings: List<Recording>
        get() = recordings.filter { it.isFavourite }
}

data class DetailUiState(
    val loading: Boolean = true,
    val recording: Recording? = null,
    val segments: List<TranscriptSegment> = emptyList(),
    val summary: Summary = Summary(),
    val busy: Boolean = false,
    val stage: ProcessingStage? = null,
    val progress: Int? = null,
    val error: String? = null,
    val speakerNames: Map<Int, String> = emptyMap()
) {
    val hasSummary: Boolean get() = summary.text.isNotBlank()
    val hasTranscript: Boolean get() = segments.isNotEmpty()
    val transcribing: Boolean get() = busy && stage == ProcessingStage.Transcribing
    val summarizing: Boolean get() = busy && stage == ProcessingStage.Summarizing
}
