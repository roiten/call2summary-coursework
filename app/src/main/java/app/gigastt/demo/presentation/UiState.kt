package app.gigastt.demo.presentation

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment

sealed interface Screen {
    data class Onboarding(val step: Step) : Screen {
        enum class Step { Welcome, Consent, Folder, Models }
    }

    data object Recordings : Screen
    data object Favourites : Screen
    data object Settings : Screen
    data class Detail(val id: Long) : Screen
}

/** Разделы нижнего меню. */
enum class MainTab { Recordings, Favourites, Settings }

data class ListUiState(
    val screen: Screen = Screen.Onboarding(Screen.Onboarding.Step.Welcome),
    val recordings: List<Recording> = emptyList(),
    val folderUri: android.net.Uri? = null,
    val folderName: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val consent: Boolean = false,
    val autoTranscribe: Boolean = true,
    val autoSummary: Boolean = true,
    val modelsReady: Boolean = false,
    val llmReady: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: String = ""
)

data class DetailUiState(
    val recording: Recording? = null,
    val segments: List<TranscriptSegment> = emptyList(),
    val summary: Summary? = null,
    /** Запись обрабатывается: без расшифровки — это распознавание, с ней — резюме. */
    val busy: Boolean = false,
    val error: String? = null
) {
    val transcribing get() = busy && segments.isEmpty()
    val summarizing get() = busy && segments.isNotEmpty()
}
