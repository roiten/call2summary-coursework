# Диаграмма классов приложения Call2Summary

Архитектура: MVVM + элементы чистой архитектуры (Presentation → Domain → Data), ручной DI (`AppContainer`), Jetpack Compose + Navigation Compose, Room, DataStore, WorkManager, SAF, локальные GigaAM/ONNX Runtime и llama.cpp.

```mermaid
classDiagram
direction LR

%% ============================ Domain: models ============================
namespace DomainModel {
    class Recording {
        <<data class>>
        +Long id
        +String title
        +String fileUri
        +Long date
        +Long duration
        +Boolean isFavourite
        +Status status
        +String preview
        +Boolean hasSummary
        +Boolean hasTranscript
    }

    class Status {
        <<enumeration>>
        NEW
        PROCESSING
        DONE
        FAILED
        +fromStored(String) Status
    }

    class TranscriptSegment {
        <<data class>>
        +Long startMs
        +Long endMs
        +Int speaker
        +String text
    }

    class Summary {
        <<data class>>
        +String text
    }

    class AppSettings {
        <<data class>>
        +String folderUri
        +Boolean autoTranscribe
        +Boolean autoSummary
        +Boolean consentAccepted
        +Long autoTranscribeEnabledAt
    }
}

%% ============================ Domain: repositories ============================
namespace DomainRepository {
    class RecordingRepository {
        <<interface>>
        +observeAll() Flow
        +observeOne(Long id) Flow
        +observeSegments(Long recordingId) Flow
        +observeSummary(Long recordingId) Flow
        +get(Long id) Recording
        +findByUri(String uri) Recording
        +save(Recording recording) Long
        +setFavourite(Long id, Boolean value)
        +setStatus(Long id, Recording.Status status)
        +updateDuration(Long id, Long durationMs)
        +hasSegments(Long id) Boolean
        +saveSegments(Long recordingId, List~TranscriptSegment~ segments)
        +saveSummary(Long recordingId, String text)
        +deleteSummary(Long recordingId)
        +delete(Long id)
        +resetProcessing()
        +clearResults()
    }

    class SettingsRepository {
        <<interface>>
        +Flow~AppSettings~ settings
        +current() AppSettings
        +setFolder(String uri)
        +setAutoTranscribe(Boolean enabled)
        +setAutoSummary(Boolean enabled)
        +setConsent(Boolean accepted)
        +setSpeakerName(Long recordingId, Int speaker, String name)
        +observeSpeakerNames(Long recordingId) Flow~Map~
    }
}

%% ============================ Domain: services ============================
namespace DomainService {
    class SpeechRecognizer {
        <<interface>>
        +transcribe(String fileUri, Function1 onProgress) List~TranscriptSegment~
    }

    class Summarizer {
        <<interface>>
        +summarize(List~TranscriptSegment~ segments, Function2 onToken) String
    }
}

%% ============================ Domain: summarizer ============================
namespace DomainSummarizer {
    class LlmBudget {
        <<object>>
        +Int CONTEXT_HIGH_RAM
        +Int CONTEXT_MID_RAM
        +Int HIGH_RAM_THRESHOLD_MB
        +Int PROMPT_OVERHEAD_TOKENS
        +Int ANSWER_TOKENS
        +Int CHARS_PER_TOKEN
        +contextTokens(Int totalRamMb) Int
        +transcriptChars(Int contextTokens) Int
    }

    class SummaryPrompts {
        <<object>>
        +render(List~TranscriptSegment~ segments) String
        +summary(String transcript) String
        +summaryFromProtocol(String protocol) String
        +protocolUpdate(String protocol, String chunk) String
        +correction(String summary, List~String~ missing) String
    }

    class TranscriptChunker {
        <<object>>
        +chunk(List~String~ lines, Int maxChars, Int overlapLines) List~String~
    }

    class SummaryVerifier {
        <<object>>
        +missingNumbers(String summary, String source) List~String~
    }
}

%% ============================ Domain: use case ============================
namespace DomainUsecase {
    class RecordingProcessor {
        -RecordingRepository recordings
        -SpeechRecognizer recognizer
        -Summarizer summarizer
        -ConcurrentHashMap running
        -MutableStateFlow progress
        +isRunning(Long id) Boolean
        +isIdle() Boolean
        +cancel(Long id)
        +process(Long id, Boolean autoSummarize) Throwable
        +summarize(Long id, List~TranscriptSegment~ segments, Function2 onToken)
    }

    class ProcessingStage {
        <<enumeration>>
        Transcribing
        Summarizing
    }

    class ProcessingProgress {
        <<data class>>
        +ProcessingStage stage
        +Int percent
    }
}

%% ============================ Data: local / Room ============================
namespace DataLocal {
    class RecordingEntity {
        <<entity>>
        +Long id
        +String title
        +String fileUri
        +Long date
        +Long duration
        +Boolean isFavourite
        +String status
    }

    class SegmentEntity {
        <<entity>>
        +Long id
        +Long recordingId
        +Long startMs
        +Long endMs
        +Int speaker
        +String text
    }

    class SummaryEntity {
        <<entity>>
        +Long recordingId
        +String text
    }

    class RecordingWithPreview {
        <<data class>>
        +RecordingEntity recording
        +String summaryPreview
        +String segmentPreview
    }

    class RecordingDao {
        <<interface, Dao>>
        +observeAll() Flow
        +observeAllWithPreview() Flow
        +observeOne(Long id) Flow
        +get(Long id) RecordingEntity
        +findByUri(String uri) RecordingEntity
        +insert(RecordingEntity recording) Long
        +updateMeta(Long id, String title, Long date, Long duration)
        +updateDuration(Long id, Long duration)
        +setFavourite(Long id, Boolean value)
        +setStatus(Long id, String status)
        +resetProcessing()
        +delete(Long id)
        +observeSegments(Long recordingId) Flow
        +segmentCount(Long recordingId) Int
        +replaceSegments(Long recordingId, List~SegmentEntity~ segments)
        +observeSummary(Long recordingId) Flow
        +saveSummary(SummaryEntity summary)
        +deleteSummary(Long recordingId)
        +clearResults()
    }

    class AppDatabase {
        <<abstract, RoomDatabase>>
        +recordingDao() RecordingDao
        +String NAME
    }
}

%% ============================ Data: repositories ============================
namespace DataRepository {
    class RecordingRepositoryImpl {
        -AppDatabase db
        -RecordingDao dao
        +observeAll() Flow
        +observeOne(Long id) Flow
        +observeSegments(Long recordingId) Flow
        +observeSummary(Long recordingId) Flow
        +get(Long id) Recording
        +findByUri(String uri) Recording
        +save(Recording recording) Long
        +setFavourite(Long id, Boolean value)
        +setStatus(Long id, Recording.Status status)
        +updateDuration(Long id, Long durationMs)
        +hasSegments(Long id) Boolean
        +saveSegments(Long recordingId, List~TranscriptSegment~ segments)
        +saveSummary(Long recordingId, String text)
        +deleteSummary(Long recordingId)
        +delete(Long id)
        +resetProcessing()
        +clearResults()
    }

    class SettingsRepositoryImpl {
        -DataStore~Preferences~ dataStore
        +Flow~AppSettings~ settings
        +current() AppSettings
        +setFolder(String uri)
        +setAutoTranscribe(Boolean enabled)
        +setAutoSummary(Boolean enabled)
        +setConsent(Boolean accepted)
        +setSpeakerName(Long recordingId, Int speaker, String name)
        +observeSpeakerNames(Long recordingId) Flow~Map~
    }
}

%% ============================ Data: scanner / SAF ============================
namespace DataScanner {
    class AudioFile {
        <<data class>>
        +String uri
        +String name
        +Long modifiedAt
    }

    class AudioFolder {
        <<data class>>
        +String name
        +List~AudioFile~ files
    }

    class AudioFileScanner {
        +scan(Uri treeUri) AudioFolder
    }

    class FolderObserver {
        <<object>>
        +observe(Context context, Uri treeUri) Flow
    }

    class SyncResult {
        <<data class>>
        +AudioFolder folder
        +List~Recording~ newRecordings
    }

    class FolderSync {
        -AudioFileScanner scanner
        -RecordingRepository recordings
        +sync(Uri treeUri) SyncResult
    }
}

%% ============================ Data: download / native stores ============================
namespace DataDownload {
    class ModelDownloader {
        -Context context
        +speechReady() Boolean
        +llmReady() Boolean
        +allReady() Boolean
        +speechProgressOnDisk() Float
        +llmProgressOnDisk() Float
        +cancelActiveDownload()
        +downloadAll(Function0 isActive, Function2 onProgress)
        +totalSizeBytes() Long
        +speechSizeMb() Long
        +llmSizeMb() Long
    }
}

namespace NativeStores {
    class ModelStore {
        <<object>>
        +dir(Context ctx) File
        +isReady(Context ctx) Boolean
        +totalBytes() Long
        +progressOnDisk(Context ctx) Float
        +download(Context ctx, Function1 onProgress, Function0 isActive)
        +sha256(File file, Function0 isActive) String
    }

    class ModelFile {
        <<data class>>
        +String localName
        +String sha256
        +String downloadUrl
        +Long sizeBytes
    }

    class LlmStore {
        <<object>>
        +MODEL_ASSET: String
        +LABEL: String
        +dir(Context ctx) File
        +isReady(Context ctx) Boolean
        +progressOnDisk(Context ctx) Float
        +sizeMb(Context ctx) Long
        +download(Context ctx, Function1 onProgress, Function0 isActive)
        +appEntry(Context ctx) AppEntry
        +parseAppEntry(String text) AppEntry
    }

    class AppEntry {
        <<data class>>
        +String modelId
        +String fileName
        +String modelUrl
        +Long sizeBytes
    }

    class HttpFetch {
        <<object>>
        +download(String url, File dest, String label, Function1 onProgress, Function0 isActive)
        +cancelActive()
    }

    class LlmEngine {
        <<object>>
        +generate(Context ctx, String prompt, Int maxTokens, Function2 onToken) String
        +contextTokens(Context ctx) Int
        +release()
    }

    class LlamaBridge {
        <<object>>
        +LIBRARY: String
        +isAvailable() Boolean
        +load(String modelPath, Int contextTokens, Int threads) Long
        +generate(Long handle, String prompt, Int maxTokens, Float temperature, Float topP, Float repeatPenalty, Function1 onToken) Int
        +cancel(Long handle)
        +free(Long handle)
    }

    class MiniJson {
        <<object>>
        +parseObject(String text) Map
    }
}

%% ============================ Data: model services ============================
namespace DataService {
    class AsrEngine {
        -Context context
        +transcribe(String fileUri, Function1 onProgress) List~TranscriptSegment~
        +groupWords(List~Word~ words) List~TranscriptSegment~
        -ensureNativeLoaded()
    }

    class Word {
        <<data class>>
        +String text
        +Double start
        +Double end
        +UInt speaker
    }

    class LlmSummarizer {
        -Context context
        +summarize(List~TranscriptSegment~ segments, Function2 onToken) String
        -verifyAndCorrect(String summary, String source) String
    }
}

%% ============================ Background ============================
namespace Background {
    class BackgroundScan {
        <<object>>
        +schedule(Context context)
        +runNow(Context context)
    }

    class FolderScanWorker {
        +doWork() Result
        -processRecording(App app, Recording recording, Boolean autoSummary)
        -foregroundInfo() ForegroundInfo
    }

    class ProgressNotifications {
        <<object>>
        +ensureChannel(Context context)
        +notifyModelProgress(Context context, String title, String text, Int percent)
        +cancelModel(Context context)
        +notifyProcessing(Context context, String title, String text, Int percent)
        +cancelProcessing(Context context)
        +processingNotification(Context context, String title, String text) Notification
    }
}

%% ============================ Presentation ============================
namespace Presentation {
    class ListUiState {
        <<data class>>
        +Boolean initialized
        +List~Recording~ recordings
        +Boolean loading
        +String error
        +Uri folderUri
        +String folderName
        +Int folderFileCount
        +Boolean consent
        +Boolean autoTranscribe
        +Boolean autoSummary
        +Boolean speechReady
        +Boolean llmReady
        +Boolean modelsReady
        +Boolean downloading
        +String downloadProgress
        +String downloadError
        +Float speechProgress
        +Float llmProgress
        +Float overallProgress
        +Long llmSizeMb
        +Long speechSizeMb
        +Map progress
        +Long storageBytes
        +Boolean folderLoading
        +String folderError
        +List~Recording~ favouriteRecordings
    }

    class DetailUiState {
        <<data class>>
        +Boolean loading
        +Recording recording
        +List~TranscriptSegment~ segments
        +Summary summary
        +Boolean busy
        +ProcessingStage stage
        +Int progress
        +String error
        +Map speakerNames
        +Boolean hasSummary
        +Boolean hasTranscript
        +Boolean transcribing
        +Boolean summarizing
    }

    class MainTab {
        <<enumeration>>
        Recordings
        Favourites
        Settings
    }

    class MainViewModel {
        -App app
        -MutableStateFlow state
        -Job folderJob
        -Job observerJob
        -Job downloadJob
        -AtomicLong downloadGeneration
        +start()
        +acceptConsent()
        +setConsent(Boolean accepted)
        +selectFolder(Uri uri)
        +refreshRecordings()
        +refreshModels()
        +downloadModels()
        +pauseDownload()
        +setAutoTranscribe(Boolean enabled)
        +setAutoSummary(Boolean enabled)
        +toggleFavourite(Recording recording)
        +deleteRecording(Recording recording, Boolean deleteAudio)
        +clearAllResults()
        +dismissError()
        +dismissFolderError()
    }

    class DetailViewModel {
        -App app
        -Long id
        -MutableStateFlow errorFlow
        -MutableStateFlow busyFlow
        -MutableStateFlow stageFlow
        +MutableStateFlow streamingSummary
        +StateFlow state
        +transcribe()
        +summarize()
        +retry()
        +cancel()
        +clearError()
        +toggleFavourite()
        +deleteSummary()
        +saveSpeakerNames(Map names)
        +delete(Boolean deleteAudio, Function0 onDone)
    }

    class AppViewModelFactory {
        -App app
        -Long recordingId
        +create(Class modelClass) T
    }

    class Errors {
        <<utility>>
        +failureMessage(Throwable error) String
    }
}

%% ============================ DI / Application ============================
namespace Core {
    class App {
        +AppContainer container
        +CoroutineScope appScope
        +onCreate()
    }

    class AppContainer {
        +AppDatabase database
        +RecordingRepository recordings
        +SettingsRepository settings
        +AudioFileScanner scanner
        +FolderSync folderSync
        +ModelDownloader downloader
        +RecordingProcessor processor
    }

    class MainActivity {
        -MainViewModel viewModel
        +onCreate(Bundle savedInstanceState)
    }

    class RecordingPlayer {
        -Context context
        -Uri uri
        -MediaPlayer player
        +Boolean isPlaying
        +Boolean isReady
        +Int durationMs
        +Int positionMs
        +String error
        +toggle()
        +pause()
        +seekTo(Int ms)
        +skip(Long deltaMs)
        +retry()
        +release()
    }
}

%% ============================ UI ============================
namespace UI {
    class Call2SummaryApp {
        <<Compose navigation>>
        +Routes
    }

    class OnboardingScreens {
        <<Compose screens>>
        +WelcomeScreen()
        +ConsentScreen()
        +FolderScreen()
        +ModelsScreen()
    }

    class RecordingsScreens {
        <<Compose screens>>
        +RecordingsScreen()
        +FavouritesScreen()
    }

    class SettingsScreens {
        <<Compose screens>>
        +SettingsScreen()
        +FolderSettingsScreen()
        +BackgroundScreen()
        +PrivacyScreen()
        +AboutScreen()
        +LicensesScreen()
        +LicenseDetailScreen()
    }

    class DetailScreen {
        <<Compose screen>>
        +DetailScreen()
        +SummaryCard()
        +SummaryInProgressCard()
        +TranscriptTurnRow()
        +FragmentSheet()
    }

    class Components {
        <<Compose UI kit>>
        +HarmonyTheme()
        +PrimaryButton()
        +TonalButton()
        +PillButton()
        +HarmonySwitch()
        +HarmonyCheckbox()
        +HarmonyCard()
        +RecordingRow()
        +WeekStrip()
        +BottomNav()
        +AudioPlayerBar()
        +HarmonyDialog()
        +BottomSheetDialog()
    }

    class Format {
        <<utility>>
        +listDateLabel(Long ms) String
        +recordingDate(Long ms) String
        +durationLabel(Long ms) String
        +clockLabel(Long ms) String
        +formatSize(Long bytes) String
        +speakerTitle(Int speaker, Map names) String
    }
}

%% ============================ Relationships ============================
Recording --> Status : status
RecordingRepository ..> Recording
RecordingRepository ..> TranscriptSegment
RecordingRepository ..> Summary
SettingsRepository ..> AppSettings
SpeechRecognizer ..> TranscriptSegment
Summarizer ..> TranscriptSegment

RecordingProcessor --> RecordingRepository
RecordingProcessor --> SpeechRecognizer
RecordingProcessor --> Summarizer
RecordingProcessor --> ProcessingProgress
ProcessingProgress --> ProcessingStage
RecordingProcessor ..> Recording

LlmSummarizer ..|> Summarizer
LlmSummarizer --> LlmEngine
LlmSummarizer --> LlmBudget
LlmSummarizer --> SummaryPrompts
LlmSummarizer --> TranscriptChunker
LlmSummarizer --> SummaryVerifier

AsrEngine ..|> SpeechRecognizer
AsrEngine --> ModelStore
AsrEngine ..> TranscriptSegment
AsrEngine ..> Word

RecordingRepositoryImpl ..|> RecordingRepository
RecordingRepositoryImpl --> AppDatabase
RecordingRepositoryImpl --> RecordingDao
RecordingRepositoryImpl ..> RecordingEntity
RecordingRepositoryImpl ..> SegmentEntity
RecordingRepositoryImpl ..> SummaryEntity
RecordingRepositoryImpl ..> Recording
RecordingRepositoryImpl ..> TranscriptSegment
RecordingRepositoryImpl ..> Summary

SettingsRepositoryImpl ..|> SettingsRepository
SettingsRepositoryImpl ..> AppSettings

AppDatabase --> RecordingDao
RecordingDao --> RecordingEntity
RecordingDao --> SegmentEntity
RecordingDao --> SummaryEntity
RecordingDao --> RecordingWithPreview
RecordingWithPreview --> RecordingEntity
RecordingEntity "1" --> "*" SegmentEntity : recordingId
RecordingEntity "1" --> "0..1" SummaryEntity : recordingId

AudioFileScanner --> AudioFolder
AudioFolder "1" --> "*" AudioFile
FolderSync --> AudioFileScanner
FolderSync --> RecordingRepository
FolderSync --> SyncResult
SyncResult --> AudioFolder
SyncResult --> Recording
FolderObserver ..> FolderSync : сигнал изменения папки

ModelDownloader --> ModelStore
ModelDownloader --> LlmStore
ModelDownloader ..> HttpFetch
ModelStore --> ModelFile
ModelStore --> HttpFetch
LlmStore --> AppEntry
LlmStore --> HttpFetch
LlmStore --> MiniJson
LlmEngine --> LlmStore
LlmEngine --> LlamaBridge

FolderScanWorker --> FolderSync
FolderScanWorker --> RecordingProcessor
FolderScanWorker --> ProgressNotifications
FolderScanWorker ..> App
BackgroundScan ..> FolderScanWorker

MainViewModel --> RecordingRepository
MainViewModel --> SettingsRepository
MainViewModel --> ModelDownloader
MainViewModel --> FolderSync
MainViewModel --> FolderObserver
MainViewModel --> RecordingProcessor
MainViewModel --> ProgressNotifications
MainViewModel --> BackgroundScan
MainViewModel --> ListUiState
MainViewModel ..> App

DetailViewModel --> RecordingRepository
DetailViewModel --> SettingsRepository
DetailViewModel --> RecordingProcessor
DetailViewModel --> DetailUiState
DetailViewModel ..> App

AppViewModelFactory --> App
AppViewModelFactory ..> MainViewModel : creates
AppViewModelFactory ..> DetailViewModel : creates

App --> AppContainer
AppContainer --> AppDatabase
AppContainer --> RecordingRepository
AppContainer --> SettingsRepository
AppContainer --> AudioFileScanner
AppContainer --> FolderSync
AppContainer --> ModelDownloader
AppContainer --> RecordingProcessor
AppContainer ..> RecordingRepositoryImpl : создаёт
AppContainer ..> SettingsRepositoryImpl : создаёт
AppContainer ..> AsrEngine : создаёт
AppContainer ..> LlmSummarizer : создаёт

MainActivity --> App
MainActivity --> MainViewModel
MainActivity --> Call2SummaryApp

Call2SummaryApp --> MainViewModel
Call2SummaryApp --> DetailViewModel
Call2SummaryApp --> OnboardingScreens
Call2SummaryApp --> RecordingsScreens
Call2SummaryApp --> SettingsScreens
Call2SummaryApp --> DetailScreen
OnboardingScreens --> ListUiState
RecordingsScreens --> ListUiState
RecordingsScreens --> Recording
SettingsScreens --> ListUiState
DetailScreen --> DetailUiState
DetailScreen --> RecordingPlayer
DetailScreen --> Components
Components --> Format
DetailScreen ..> Errors
MainViewModel ..> Errors
DetailViewModel ..> Errors
```
