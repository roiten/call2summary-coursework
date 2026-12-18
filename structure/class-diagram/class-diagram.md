> **Внимание:** код приведён к упрощённой архитектуре из `class-diagram-mvp.md` (3 таблицы, без use case-ов, добавлены `RecordingProcessor` и фоновый `FolderScanWorker`). Эта диаграмма описывает прежний, расширенный вариант.

# Диаграмма классов — фактическая архитектура

Соответствует коду в `app/src/main/java/app/gigastt/demo` на текущий момент.

- **Presentation** — Compose + один `AppViewModel` (`mutableStateOf(AppUiState)`), без библиотеки навигации: экран выбирается по `AppUiState.screen`, раздел — по `AppUiState.tab`.
- **Domain** — модели, интерфейсы репозиториев, use case-ы и сервисы суммаризации. Ни Room, ни `Uri`, ни JNI здесь нет.
- **Data** — Room (сущности, DAO, мапперы), DataStore для настроек, SAF-чтение папки.
- **Infrastructure** — нативное распознавание (`gigastt-uniffi` → `Engine`), локальная LLM (`LlamaBridge` → llama.cpp), загрузка весов (`ModelStore`, `LlmStore`).
- **DI** — ручной `AppContainer` (синглтон на процесс), без Hilt.

```mermaid

classDiagram

    %% ============================================================
    %% PRESENTATION
    %% ============================================================
    class MainActivity {
        <<presentation>>
        -backgroundCrash String
        +onCreate(Bundle)
        -installUncaughtExceptionGuard()
        -crashReport(Throwable) String
        +onDestroy()
    }
    class AppViewModel {
        <<presentation, AndroidViewModel>>
        +state AppUiState
        +start()
        +setConsent(Boolean)
        +acceptConsent()
        +selectFolder(Uri)
        +continueFromFolder()
        +downloadModels()
        +refreshRecordings()
        +openRecording(Recording)
        +retryTranscription()
        +cancelTranscription()
        +requestSummary()
        +cancelSummary()
        +toggleFavourite(Recording)
        +deleteRecording(Recording, Boolean)
        +selectTab(MainTab)
        +setAutoTranscribe(Boolean)
        +setAutoSummary(Boolean)
        +back()
        -loadFolder(Uri)
        -process(Recording, Boolean)
        -observeDetails(Recording)
        -audioDurationMs(String) Long
    }
    class AppUiState {
        <<presentation>>
        +screen AppScreen
        +tab MainTab
        +consent Boolean
        +modelsReady Boolean
        +llmReady Boolean
        +downloading Boolean
        +downloadProgress String
        +speechProgress String
        +llmProgress String
        +error String
        +folderUri Uri
        +folderName String
        +loadingFiles Boolean
        +recordings List~Recording~
        +selectedRecording Recording
        +transcription Transcription
        +transcriptionPercent Int
        +transcriptionEtaMs Long
        +summary Summary
        +summarizing Boolean
        +summaryPercent Int
        +summaryProgress String
        +summaryError String
        +autoTranscribe Boolean
        +autoSummary Boolean
    }
    class AppScreen {
        <<enumeration>>
        Welcome
        Consent
        Folder
        Models
        Recordings
        Detail
    }
    class MainTab {
        <<enumeration>>
        Recordings
        Favourites
        Settings
    }
    class Call2SummaryApp {
        <<Composable root>>
        +Call2SummaryApp(state, callbacks)
        +CrashOverlay(message, onDismiss)
    }
    class OnboardingScreens {
        <<Composables>>
        +WelcomeScreen(onStart)
        +ConsentScreen(state, onConsent, onAccept, onBack)
        +FolderScreen(state, onPick, onContinue, onBack)
        +ModelsScreen(state, onDownload, onBack)
    }
    class RecordingsScreens {
        <<Composables>>
        +RecordingListScreen(state, onRefresh, onOpen, onPickFolder)
        +FavouritesScreen(state, onOpen, onToggleFavourite, onRefresh)
        +SettingsScreen(state, onPickFolder, onRefresh, onAutoTranscribe, onAutoSummary)
        +RecordList(title, records, listState, selectedDay)
        +ErrorCard(message)
    }
    class RecordingDetailScreen {
        <<Composable>>
        +RecordingDetailScreen(recording, transcription, summary, callbacks)
        +SummaryBlock(summary, summarizing, progress)
        +TranscriptTurn(segment, canSeek, onSeek)
    }
    class UiKit {
        <<Composables>>
        +HeroHeader(title, subtitle, tint, onBack)
        +WeekStrip(days, selectedDay, daysWithRecords, onSelect)
        +RecordRow(recording, onClick, onToggleFavourite)
        +RecordAvatar(recording, size)
        +StatusBadge(status)
        +FloatingNav(selected, onSelect)
        +SettingsRow(icon, title, subtitle, trailing)
        +SettingsSwitch(checked, onCheckedChange)
        +PillButton(text, onClick, tonal, outlined, danger)
        +Chip(text, icon, tonal)
        +HintCard(icon, text)
        +EmptyState(icon, title, text, action)
    }
    class Formatters {
        <<file functions>>
        +startOfDay(ms) Long
        +dayKey(ms) Int
        +dayLabel(ms) String
        +dayOfWeekShort(ms) String
        +timeLabel(ms) String
        +durationLabel(ms) String
        +firstLine(text) String
        +displayName(title) String
    }
    class PlayerUi {
        <<Composables>>
        +rememberRecordingPlayer(uri) RecordingPlayer
        +RecordingPlayerBar(player)
        +formatPlaybackTime(ms) String
    }
    class RecordingPlayer {
        <<presentation state>>
        +isPlaying Boolean
        +isReady Boolean
        +durationMs Int
        +positionMs Int
        +error String
        +toggle()
        +seekTo(Int)
        +retry()
        +release()
        +setForeground(Boolean)
    }

    %% ============================================================
    %% DOMAIN: MODELS
    %% ============================================================
    class Recording {
        <<domain model>>
        +id Long
        +title String
        +fileUri String
        +dateTime Long
        +duration Long
        +isFavourite Boolean
        +status RecordingStatus
        +sizeBytes Long
        +summaryPreview String
        +transcriptPreview String
    }
    class RecordingStatus {
        <<enumeration>>
        New
        Transcribing
        Transcribed
        Summarizing
        Done
        Failed
        +allowsTranscription Boolean
        +allowsSummary Boolean
        +fromStorage(value) RecordingStatus
    }
    class TranscriptSegment {
        <<domain model>>
        +id Long
        +speakerId Long
        +speakerNumber Int
        +speakerName String
        +startMs Long
        +endMs Long
        +text String
    }
    class Transcription {
        <<sealed interface>>
        Absent
        Processing
        Ready(segments, durationMs)
        Failed(message)
    }
    class Speaker {
        <<domain model>>
        +id Long
        +speakerCode String
        +speakerName String
        +phoneNumber String
    }
    class Summary {
        <<domain model>>
        +text String
        +createdAt Long
        +isEmpty Boolean
    }
    class RecordingDetails {
        <<domain model>>
        +recording Recording
        +transcription Transcription
        +summary Summary
    }
    class Settings {
        <<domain model>>
        +audioDirUri String
        +autoTranscribeEnabled Boolean
        +autoSummaryEnabled Boolean
        +consentAccepted Boolean
        +createdAt Long
        +canProcessAutomatically Boolean
    }

    %% ============================================================
    %% DOMAIN: REPOSITORIES
    %% ============================================================
    class RecordingRepository {
        <<interface>>
        +observeRecordings() Flow~List~Recording~~
        +findByUri(fileUri) Recording
        +upsertScanned(recording) Recording
        +observeDetails(recordingId) Flow~RecordingDetails~
        +setFavourite(recordingId, isFavourite)
        +delete(recordingId)
        +updateStatus(recordingId, status)
        +saveTranscription(recordingId, segments, durationMs, speakerCodes)
        +saveSummary(recordingId, summary)
    }
    class SettingsRepository {
        <<interface>>
        +observeSettings() Flow~Settings~
        +current() Settings
        +setAudioDirUri(uri)
        +setConsentAccepted(accepted)
        +setAutoTranscribeEnabled(enabled)
        +setAutoSummaryEnabled(enabled)
    }

    %% ============================================================
    %% DOMAIN: USE CASES
    %% ============================================================
    class ObserveRecordingsUseCase {
        <<use case>>
        +invoke() Flow~List~Recording~~
    }
    class ObserveRecordingDetailsUseCase {
        <<use case>>
        +invoke(recordingId) Flow~RecordingDetails~
    }
    class ScanRecordingsUseCase {
        <<use case>>
        +invoke(scanned) ScanResult
    }
    class ScanResult {
        <<data, nested in ScanRecordingsUseCase>>
        +added List~Recording~
        +updatedCount Int
        +hasChanges Boolean
    }
    class ProcessRecordingUseCase {
        <<use case>>
        +invoke(recording, transcribe, summarize, autoSummary) ProcessingResult
    }
    class RecognitionOutput {
        <<data, nested in ProcessRecordingUseCase>>
        +segments List~TranscriptSegment~
        +durationMs Long
        +speakerCodes Map~Int,String~
    }
    class ProcessingResult {
        <<data, nested in ProcessRecordingUseCase>>
        +transcriptionSaved Boolean
        +summarySaved Boolean
        +error Throwable
    }
    class BuildSummaryUseCase {
        <<use case>>
        +invoke(segments, generate, onProgress, onToken) SummaryResult
        -finalize(draft, source, chunks, generate) SummaryResult
    }
    class SummaryProgress {
        <<data, nested Progress in BuildSummaryUseCase>>
        +done Int
        +total Int
        +percent Int
    }
    class SummaryResult {
        <<data, nested Result in BuildSummaryUseCase>>
        +text String
        +chunks Int
        +unsupportedNumbers List~String~
        +corrected Boolean
    }
    class ToggleFavouriteUseCase {
        <<use case>>
        +invoke(recording)
    }
    class DeleteRecordingUseCase {
        <<use case>>
        +invoke(recording)
    }

    %% ============================================================
    %% DOMAIN: SUMMARIZER / TRANSCRIPT SERVICES
    %% ============================================================
    class TranscriptChunker {
        <<domain service>>
        +chunk(segments) List~TranscriptChunk~
        +render(segments) String
        -splitIfTooLong(segment) List~TranscriptSegment~
    }
    class TranscriptChunk {
        <<data>>
        +index Int
        +segments List~TranscriptSegment~
        +estimatedTokens Int
        +text String
    }
    class TokenEstimator {
        <<domain service>>
        +estimate(text) Int
        +fits(text, tokens) Boolean
    }
    class LlmBudget {
        <<domain service>>
        +isSupported(totalRamMb) Boolean
        +contextTokens(totalRamMb) Int
        +chunkTokens(contextTokens) Int
    }
    class SummaryPrompts {
        <<domain service>>
        +noteUpdate(notes, chunk) String
        +finalFromNotes(notes) String
        +finalFromTranscript(transcript) String
        +correctSummary(draft, source, problems) String
    }
    class SummaryFormatter {
        <<domain service>>
        +format(raw) String
        +problems(draft, source) List~String~
        +sectionBody(text, section) String
    }
    class SummaryVerifier {
        <<domain service>>
        +unsupportedNumbers(summary, source) List~String~
        +violationRatio(summary, source) Double
    }
    class SpeakerNormalizer {
        <<domain service>>
        +normalize(segments, minShare, maxSpeakers) List~TranscriptSegment~
        +speechBySpeaker(segments) Map~UInt,Long~
    }

    %% ============================================================
    %% DATA: ROOM + SETTINGS
    %% ============================================================
    class RoomRecordingRepository {
        <<repository impl>>
        -numbered(speakers) Map~Long,Pair~
    }
    class DataStoreSettingsRepository {
        <<repository impl>>
        -edit(block)
    }
    class GigaSttDatabase {
        <<RoomDatabase>>
        +callRecordDao() CallRecordDao
        +transcriptionDao() TranscriptionDao
        +summaryDao() SummaryDao
        +get(context) GigaSttDatabase
    }
    class CallRecordDao {
        <<dao>>
        +observeAll() Flow~List~CallRecordEntity~~
        +observeById(id) Flow~CallRecordEntity~
        +observePreviews() Flow~List~RecordingPreviewRow~~
        +findById(id) CallRecordEntity
        +findByUri(fileUri) CallRecordEntity
        +insert(entity) Long
        +update(entity)
        +setFavourite(id, isFavourite)
        +setStatus(id, status)
        +setDuration(id, durationMs)
        +updateFileMeta(id, title, dateTime, sizeBytes)
        +deleteById(id)
    }
    class RecordingPreviewRow {
        <<projection>>
        +callId Long
        +summaryText String
        +transcriptText String
    }
    class TranscriptionDao {
        <<dao>>
        +observeByCallId(callId) Flow~TranscriptionEntity~
        +findByCallId(callId) TranscriptionEntity
        +observeSegments(transcriptionId) Flow~List~TranscriptionSegmentEntity~~
        +segments(transcriptionId) List~TranscriptionSegmentEntity~
        +observeSpeakers(callId) Flow~List~SpeakerEntity~~
        +speakers(callId) List~SpeakerEntity~
        +upsertTranscription(entity) Long
        +insertSpeakers(speakers) List~Long~
        +insertSegments(segments)
        +deleteSegments(transcriptionId)
        +deleteByCallId(callId)
    }
    class SummaryDao {
        <<dao>>
        +observeByCallId(callId) Flow~SummaryEntity~
        +findByCallId(callId) SummaryEntity
        +upsert(entity) Long
        +deleteByCallId(callId)
    }
    class CallRecordEntity {
        <<entity, CALL_RECORD>>
        +id Long
        +title String
        +fileUri String
        +duration Long
        +dateTime Long
        +isFavourite Boolean
        +status String
        +sizeBytes Long
    }
    class TranscriptionEntity {
        <<entity, TRANSCRIPTION>>
        +id Long
        +callId Long
        +duration Long
        +createdAt Long
    }
    class SpeakerEntity {
        <<entity, SPEAKER>>
        +id Long
        +callId Long
        +speakerCode String
        +speakerName String
        +phoneNumber String
    }
    class TranscriptionSegmentEntity {
        <<entity, TRANSCRIPTION_SEGMENT>>
        +id Long
        +transcriptionId Long
        +speakerId Long
        +startTime Long
        +endTime Long
        +text String
    }
    class SummaryEntity {
        <<entity, SUMMARY>>
        +id Long
        +callId Long
        +text String
        +createdAt Long
    }
    class RecordingMappers {
        <<mappers, file functions>>
        +callRecordToDomain() Recording
        +recordingToEntity() CallRecordEntity
        +summaryToDomain() Summary
        +summaryToEntity(callId) SummaryEntity
        +segmentToDomain(speakers) TranscriptSegment
    }

    %% ============================================================
    %% DATA: SAF / AUDIO HELPERS
    %% ============================================================
    class AudioDocument {
        <<data>>
        +documentId String
        +name String
        +mimeType String
        +modifiedAt Long
        +sizeBytes Long
    }
    class TranscriptWord {
        <<engine DTO>>
        +text String
        +startSeconds Double
        +endSeconds Double
        +speaker UInt
    }
    class AudioFiles {
        <<file functions, Recordings.kt>>
        +isAudioFile(name, mimeType) Boolean
        +sortedAudioDocuments(documents) List~AudioDocument~
        +groupTranscriptSegments(words) List~TranscriptSegment~
    }
    class FolderScan {
        <<file functions, AppViewModel.kt>>
        +queryFolder(context, treeUri) RecordingFolder
    }
    class RecordingFolder {
        <<data>>
        +name String
        +recordings List~RecordingFolderFile~
    }
    class RecordingFolderFile {
        <<data>>
        +uri Uri
        +name String
        +modifiedAt Long
        +sizeBytes Long
    }

    %% ============================================================
    %% INFRASTRUCTURE: ASR (gigastt-uniffi)
    %% ============================================================
    class NativeWorker {
        <<object, ASR worker>>
        -dispatcher
        -engine Engine
        +transcribe(context, recording, onCopyProgress, onDecodeStart) RecognitionOutput
        -extensionFor(context, uri, name) String
    }
    class Engine {
        <<uniffi>>
        +transcribeFile(path) Transcript
    }
    class Transcript {
        <<uniffi DTO>>
        +words List~Word~
        +durationS Double
    }
    class Word {
        <<uniffi DTO>>
        +text String
        +startS Double
        +endS Double
        +speaker UInt
    }

    %% ============================================================
    %% INFRASTRUCTURE: LLM (llama.cpp) + MODELS
    %% ============================================================
    class LlmEngine {
        <<object, LLM transport>>
        +generate(context, prompt, maxTokens, onToken) String
        +release()
        -ensureLoaded(context, contextTokens) Long
        -contextTokens(context) Int
    }
    class LlamaBridge {
        <<JNI>>
        +isAvailable() Boolean
        +load(modelPath, contextTokens, threads) Long
        +generate(handle, prompt, maxTokens, temperature, topP, repeatPenalty, onToken) Int
        +cancel(handle)
        +free(handle)
        +cpuFeatures() String
    }
    class LlamaCallback {
        <<JNI callback>>
        +onToken(piece)
    }
    class LlmStore {
        <<object, weights>>
        +appEntry(context) AppEntry
        +modelFile(context, entry) File
        +isReady(context) Boolean
        +download(context, onProgress)
        +dir(context) File
        +sizeMb(context) Long
    }
    class AppEntry {
        <<data>>
        +modelId String
        +fileName String
        +modelUrl String
        +sizeBytes Long
    }
    class ModelStore {
        <<object, weights>>
        +FILES List~ModelFile~
        +dir(context) File
        +isReady(context) Boolean
        +download(context, onProgress)
    }
    class ModelFile {
        <<data>>
        +localName String
        +sha256 String
        +downloadUrl String
    }

    %% ============================================================
    %% DI
    %% ============================================================
    class AppContainer {
        <<di>>
        +recordings RecordingRepository
        +settings SettingsRepository
        +observeRecordings ObserveRecordingsUseCase
        +observeRecordingDetails ObserveRecordingDetailsUseCase
        +scanRecordings ScanRecordingsUseCase
        +processRecording ProcessRecordingUseCase
        +buildSummary BuildSummaryUseCase
        +toggleFavourite ToggleFavouriteUseCase
        +deleteRecording DeleteRecordingUseCase
        +get(context) AppContainer
    }

    %% ============================================================
    %% RELATIONS: PRESENTATION
    %% ============================================================
    MainActivity --> AppViewModel : creates
    MainActivity --> Call2SummaryApp : setContent
    MainActivity ..> LlmEngine : release on destroy

    Call2SummaryApp --> AppUiState : reads
    Call2SummaryApp --> OnboardingScreens
    Call2SummaryApp --> RecordingsScreens
    Call2SummaryApp --> RecordingDetailScreen
    Call2SummaryApp --> UiKit
    Call2SummaryApp --> MainTab

    OnboardingScreens --> UiKit
    RecordingsScreens --> UiKit
    RecordingsScreens --> Formatters
    RecordingDetailScreen --> UiKit
    RecordingDetailScreen --> Formatters
    RecordingDetailScreen --> PlayerUi
    PlayerUi --> RecordingPlayer

    AppViewModel --> AppUiState : holds
    AppUiState --> AppScreen
    AppUiState --> MainTab
    AppUiState --> Recording
    AppUiState --> Transcription
    AppUiState --> Summary

    %% ============================================================
    %% RELATIONS: DOMAIN
    %% ============================================================
    Recording --> RecordingStatus
    RecordingDetails --> Recording
    RecordingDetails --> Transcription
    RecordingDetails --> Summary
    Transcription --> TranscriptSegment
    TranscriptSegment --> Speaker

    AppViewModel --> AppContainer : delegates
    AppContainer --> RecordingRepository
    AppContainer --> SettingsRepository
    AppContainer --> GigaSttDatabase
    AppContainer --> ObserveRecordingsUseCase
    AppContainer --> ObserveRecordingDetailsUseCase
    AppContainer --> ScanRecordingsUseCase
    AppContainer --> ProcessRecordingUseCase
    AppContainer --> BuildSummaryUseCase
    AppContainer --> ToggleFavouriteUseCase
    AppContainer --> DeleteRecordingUseCase
    AppContainer ..> LlmBudget : sizes chunks

    ObserveRecordingsUseCase --> RecordingRepository
    ObserveRecordingDetailsUseCase --> RecordingRepository
    ScanRecordingsUseCase --> RecordingRepository
    ScanRecordingsUseCase --> SettingsRepository
    ScanRecordingsUseCase ..> ScanResult
    ProcessRecordingUseCase --> RecordingRepository
    ProcessRecordingUseCase ..> RecognitionOutput
    ProcessRecordingUseCase ..> ProcessingResult
    ToggleFavouriteUseCase --> RecordingRepository
    DeleteRecordingUseCase --> RecordingRepository

    BuildSummaryUseCase --> TranscriptChunker
    BuildSummaryUseCase --> SummaryPrompts
    BuildSummaryUseCase --> SummaryFormatter
    BuildSummaryUseCase --> SummaryVerifier
    BuildSummaryUseCase ..> SummaryProgress
    BuildSummaryUseCase ..> SummaryResult
    TranscriptChunker --> TokenEstimator
    TranscriptChunker ..> TranscriptChunk
    TranscriptChunk --> TranscriptSegment
    SummaryFormatter ..> SummaryPrompts

    %% ============================================================
    %% RELATIONS: DATA
    %% ============================================================
    RoomRecordingRepository ..|> RecordingRepository
    DataStoreSettingsRepository ..|> SettingsRepository

    RoomRecordingRepository --> GigaSttDatabase
    RoomRecordingRepository --> RecordingMappers
    RoomRecordingRepository ..> Recording
    RoomRecordingRepository ..> RecordingDetails
    SettingsRepository ..> Settings

    GigaSttDatabase --> CallRecordDao
    GigaSttDatabase --> TranscriptionDao
    GigaSttDatabase --> SummaryDao

    CallRecordDao --> CallRecordEntity
    CallRecordDao ..> RecordingPreviewRow
    TranscriptionDao --> TranscriptionEntity
    TranscriptionDao --> SpeakerEntity
    TranscriptionDao --> TranscriptionSegmentEntity
    SummaryDao --> SummaryEntity

    RecordingMappers ..> CallRecordEntity
    RecordingMappers ..> Recording
    RecordingMappers ..> SummaryEntity
    RecordingMappers ..> Summary
    RecordingMappers ..> TranscriptionSegmentEntity
    RecordingMappers ..> TranscriptSegment

    %% ============================================================
    %% RELATIONS: SAF / ASR / LLM
    %% ============================================================
    AppViewModel ..> FolderScan : scans tree
    FolderScan ..> RecordingFolder
    RecordingFolder ..> RecordingFolderFile
    RecordingFolderFile ..> AudioDocument
    AudioFiles ..> AudioDocument
    AudioFiles ..> TranscriptSegment

    AppViewModel --> NativeWorker : transcribe
    AppViewModel --> LlmEngine : generate
    AppViewModel --> ModelStore : readiness
    AppViewModel --> LlmStore : readiness

    NativeWorker --> Engine
    NativeWorker --> SpeakerNormalizer
    NativeWorker --> AudioFiles : groups words
    NativeWorker ..> TranscriptWord
    NativeWorker ..> RecognitionOutput
    Engine ..> Transcript
    Transcript --> Word

    LlmEngine --> LlamaBridge
    LlmEngine --> LlmStore
    LlmEngine --> LlmBudget
    LlamaBridge --> LlamaCallback
    LlmStore --> ModelStore
    LlmStore ..> AppEntry
    ModelStore ..> ModelFile
```

## Пояснения к решениям

- **Почему use case-ы, а не логика во ViewModel.** Конвейер «распознать → сохранить → при необходимости резюмировать» нужен и из UI, и из фоновой обработки; `ProcessRecordingUseCase` — единственная точка, где живут правила статусов.
- **Почему движки передаются лямбдами.** `ProcessRecordingUseCase` и `BuildSummaryUseCase` не знают про `Engine`/`LlamaBridge`, поэтому тестируются на фейках без устройства.
- **Почему настройки в DataStore, а не в таблице.** Набор настроек один; `AUDIO_SETTINGS` из ER-диаграммы осталась только как логическая сущность (ключи DataStore).
- **Почему `RecordingPreviewRow` — отдельная проекция.** Список не должен тянуть полные тексты резюме и расшифровки; подзапросы отдают только первые строки.
- **Границы слоёв.** `domain` не импортирует ни `androidx.room`, ни `android.net.Uri`, ни `uniffi`; `presentation` работает только с доменными моделями и `AppContainer`.

## Вариант для сравнения

`class-diagram-mvp.md` — та же предметная область, но глазами студента: MVVM и три слоя сохранены, а use case-ы, чанкинг, DI-контейнер и лишние сущности убраны как избыточные для MVP. В документе есть таблица «что упрощено и когда это сломается» — удобно, чтобы на защите показать разницу между учебным минимумом и текущим запасом.

