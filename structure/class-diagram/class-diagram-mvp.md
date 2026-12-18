# Диаграмма классов — учебный MVP (MVVM + три слоя)

Диаграмма соответствует коду в `app/src/main/java/app/gigastt/demo`: MVVM и три слоя
соблюдены, инфраструктурный запас срезан до того, что реально нужно приложению.
Предыдущая, более тяжёлая архитектура описана в `class-diagram.md`.

Что сохранено, потому что это и есть предмет изучения:

- **Presentation** — Compose-экраны, состояние ViewModel, ViewModel переживает поворот;
- **Domain** — модели, интерфейсы репозиториев и сервисов, `RecordingProcessor`; никаких `Entity`, `Uri` и JNI;
- **Data** — Room, SharedPreferences, SAF, обёртки над движками распознавания и LLM;
- зависимости идут только внутрь: presentation → domain ← data.

Что упрощено, потому что для MVP это overhead (подробнее — в таблице ниже):

- нет отдельных use case-ов — ViewModel вызывает репозиторий и сервисы напрямую, а общий
  сценарий «расшифровать и составить резюме» собран в одном классе `RecordingProcessor`;
- нет чанкинга, оценки токенов, верификатора и форматтера — один промпт в LLM;
- три таблицы и один DAO; спикер — это `Int` в сегменте, таблицы `SPEAKER` нет;
- SharedPreferences вместо DataStore, преобразования Entity ⇄ модель — прямо в репозитории;
- нет DI-контейнера: зависимости создаются в `App`, ViewModel — через фабрику;
- навигация — `sealed Screen` и `when`, без Navigation Compose.

**Фоновая автообработка.** `BackgroundScan` ставит в WorkManager периодическую (раз в 15 минут)
и разовую задачу `FolderScanWorker`. Воркер читает выбранную папку (`FolderSync`), регистрирует
новые файлы со статусом `NEW` и, если включена «Авторасшифровка», передаёт каждый файл в
`RecordingProcessor` — приложение при этом может быть закрыто. Источник истины о ходе обработки —
статус записи в базе: и список, и карточка, и воркер видят одно и то же.

```mermaid
classDiagram

    %% ============================================================
    %% PRESENTATION
    %% ============================================================
    class MainActivity {
        <<presentation>>
        +onCreate(Bundle)
    }
    class MainViewModel {
        <<presentation, ViewModel>>
        +state ListUiState
        +selectFolder(Uri)
        +refreshRecordings()
        +openRecording(Recording)
        +back()
        +toggleFavourite(Recording)
        +deleteRecording(Recording, Boolean)
        +setAutoTranscribe(Boolean)
        +setAutoSummary(Boolean)
        +acceptConsent()
        +downloadModels()
    }
    class DetailViewModel {
        <<presentation, ViewModel>>
        +state StateFlow~DetailUiState~
        +transcribe()
        +summarize()
        +cancel()
    }
    class ListUiState {
        <<data>>
        +screen Screen
        +recordings List~Recording~
        +folderUri Uri
        +loading Boolean
        +error String
        +autoTranscribe Boolean
        +autoSummary Boolean
    }
    class DetailUiState {
        <<data>>
        +recording Recording
        +segments List~TranscriptSegment~
        +summary Summary
        +busy Boolean
        +error String
    }
    class Screen {
        <<sealed>>
        Onboarding
        Recordings
        Favourites
        Settings
        Detail
    }
    class Screens {
        <<Composables>>
        +Call2SummaryApp(model)
        +RecordingListScreen(state)
        +RecordingDetailScreen(state)
        +SettingsScreen(state)
        +RecordRow(recording)
    }
    class AudioPlayer {
        <<presentation helper>>
        +play()
        +pause()
        +seekTo(Int)
    }
    class AppViewModelFactory {
        <<presentation>>
        +create(modelClass) ViewModel
    }

    %% ============================================================
    %% DOMAIN
    %% ============================================================
    class Recording {
        <<domain model>>
        +id Long
        +title String
        +fileUri String
        +date Long
        +duration Long
        +isFavourite Boolean
        +status Status
    }
    class Status {
        <<enumeration>>
        NEW
        PROCESSING
        DONE
        FAILED
    }
    class TranscriptSegment {
        <<domain model>>
        +startMs Long
        +endMs Long
        +speaker Int
        +text String
    }
    class Summary {
        <<domain model>>
        +text String
    }
    class AppSettings {
        <<domain model>>
        +folderUri String
        +autoTranscribe Boolean
        +autoSummary Boolean
        +consentAccepted Boolean
    }
    class RecordingProcessor {
        <<domain>>
        +process(id, withSummary) Throwable
        +summarize(id, segments)
        +cancel(id)
        +isRunning(id) Boolean
    }
    class RecordingRepository {
        <<interface>>
        +observeAll() Flow~List~Recording~~
        +observeOne(id) Flow~Recording~
        +observeSegments(id) Flow~List~TranscriptSegment~~
        +observeSummary(id) Flow~Summary~
        +save(recording) Long
        +setFavourite(id, value)
        +setStatus(id, status)
        +hasSegments(id) Boolean
        +saveSegments(id, segments)
        +saveSummary(id, text)
        +delete(id)
        +resetProcessing()
    }
    class SettingsRepository {
        <<interface>>
        +get() AppSettings
        +setFolder(uri)
        +setAutoTranscribe(value)
        +setAutoSummary(value)
        +setConsent(value)
    }
    class SpeechRecognizer {
        <<interface>>
        +transcribe(fileUri) List~TranscriptSegment~
    }
    class Summarizer {
        <<interface>>
        +summarize(segments) String
    }

    %% ============================================================
    %% DATA
    %% ============================================================
    class RecordingRepositoryImpl {
        <<data, repository>>
        -dao RecordingDao
        -toModel(entity) Recording
        -toEntity(model) RecordingEntity
    }
    class SettingsRepositoryImpl {
        <<data, repository>>
        -prefs SharedPreferences
    }
    class RecordingDao {
        <<dao>>
        +observeAll() Flow~List~RecordingEntity~~
        +observeOne(id) Flow~RecordingEntity~
        +insert(entity) Long
        +updateMeta(id, title, date, duration)
        +setStatus(id, status)
        +delete(id)
        +observeSegments(id) Flow~List~SegmentEntity~~
        +insertSegments(segments)
        +deleteSegments(id)
        +observeSummary(id) Flow~SummaryEntity~
        +saveSummary(entity)
    }
    class AppDatabase {
        <<RoomDatabase>>
        +recordingDao() RecordingDao
    }
    class RecordingEntity {
        <<table recordings>>
        +id Long
        +title String
        +fileUri String
        +date Long
        +duration Long
        +isFavourite Boolean
        +status String
    }
    class SegmentEntity {
        <<table segments>>
        +id Long
        +recordingId Long
        +startMs Long
        +endMs Long
        +speaker Int
        +text String
    }
    class SummaryEntity {
        <<table summaries>>
        +recordingId Long
        +text String
    }
    class AudioFileScanner {
        <<data, SAF>>
        +scan(treeUri) AudioFolder
    }
    class FolderSync {
        <<data>>
        +sync(folder) AudioFolder
    }
    class AsrEngine {
        <<data, gigastt-uniffi>>
        +transcribe(fileUri) List~TranscriptSegment~
    }
    class LlmEngine {
        <<data, llama.cpp>>
        +generate(ctx, prompt, maxTokens) String
        +release()
    }
    class LlmSummarizer {
        <<data>>
        +summarize(segments) String
    }
    class ModelDownloader {
        <<data, weights>>
        +allReady() Boolean
        +downloadAll(onProgress)
    }
    class BackgroundScan {
        <<background>>
        +schedule(context)
        +runNow(context)
    }
    class FolderScanWorker {
        <<WorkManager>>
        +doWork() Result
    }
    class App {
        <<Application, manual DI>>
        +recordings RecordingRepository
        +settings SettingsRepository
        +folderSync FolderSync
        +downloader ModelDownloader
        +processor RecordingProcessor
    }

    %% ============================================================
    %% RELATIONS
    %% ============================================================
    MainActivity --> MainViewModel : viewModel(factory)
    MainActivity --> Screens : setContent
    MainActivity --> AppViewModelFactory : creates
    Screens --> DetailViewModel : viewModel(factory)

    MainViewModel --> ListUiState : holds
    DetailViewModel --> DetailUiState : holds
    ListUiState --> Screen
    ListUiState --> Recording
    DetailUiState --> Recording
    DetailUiState --> TranscriptSegment
    DetailUiState --> Summary

    Screens --> ListUiState : reads
    Screens --> DetailUiState : reads
    Screens --> AudioPlayer

    MainViewModel --> RecordingRepository
    MainViewModel --> SettingsRepository
    MainViewModel --> FolderSync
    MainViewModel --> RecordingProcessor
    MainViewModel ..> ModelDownloader
    MainViewModel ..> BackgroundScan

    DetailViewModel --> RecordingRepository
    DetailViewModel --> SettingsRepository
    DetailViewModel --> RecordingProcessor

    RecordingProcessor --> RecordingRepository
    RecordingProcessor --> SpeechRecognizer
    RecordingProcessor --> Summarizer

    AppViewModelFactory ..> App : takes dependencies
    App --> RecordingRepositoryImpl
    App --> SettingsRepositoryImpl
    App --> FolderSync
    App --> AsrEngine
    App --> LlmSummarizer
    App --> RecordingProcessor
    App --> BackgroundScan : schedule

    BackgroundScan --> FolderScanWorker : WorkManager
    FolderScanWorker --> App : getting dependencies
    FolderScanWorker --> RecordingProcessor : new files, autoTranscribe

    RecordingRepositoryImpl ..|> RecordingRepository
    SettingsRepositoryImpl ..|> SettingsRepository
    AsrEngine ..|> SpeechRecognizer
    LlmSummarizer ..|> Summarizer

    FolderSync --> AudioFileScanner
    FolderSync --> RecordingRepository

    RecordingRepositoryImpl --> RecordingDao
    RecordingRepositoryImpl ..> Recording
    RecordingRepositoryImpl ..> TranscriptSegment
    RecordingRepositoryImpl ..> Summary
    SettingsRepositoryImpl ..> AppSettings

    AppDatabase --> RecordingDao
    RecordingDao --> RecordingEntity
    RecordingDao --> SegmentEntity
    RecordingDao --> SummaryEntity

    LlmSummarizer --> LlmEngine
    Recording --> Status
```

## Чем MVP отличается от прежнего кода

| Решение | Раньше | В учебном MVP | Почему для MVP нормально | Когда сломается |
|---|---|---|---|---|
| Use case-ы | 7 классов в `domain/usecase` | ViewModel вызывает репозиторий; общий сценарий в `RecordingProcessor` | Сценариев мало | Появятся сложные правила статусов — класс придётся делить |
| Резюме | Чанкер, бюджет, верификатор, форматтер | Один промпт, транскрипт обрезается по символам | Демо-звонки короткие | Длинная запись не влезет в контекст |
| Спикеры | Таблица `SPEAKER` + нормализатор | `speaker: Int` из движка | В демо два собеседника | Шум диаризации попадёт в UI и промпт |
| Схема БД | 5 таблиц, 3 DAO, отдельный маппер | 3 таблицы, 1 DAO, маппинг в репозитории | Схема читается с одного экрана | Рост числа сущностей превратит DAO в свалку |
| Настройки | DataStore | SharedPreferences за тем же интерфейсом | Пара флагов и строка | Нет реактивности |
| DI | `AppContainer` | Зависимости в `App` + фабрика ViewModel | Мало зависимостей | Скрытые связи |
| Обработка | `viewModelScope`, пока открыт экран | `RecordingProcessor` в области приложения + WorkManager | Работает и при закрытом приложении | Периодичность WorkManager не меньше 15 минут |
| Список | Проекция с превью | Название, дата, длительность, статус | Меньше запросов | Список менее информативен |
| Навигация | `AppUiState.tab` | `sealed Screen` + `when` | Экранов мало | Нет deep links и восстановления стека |

## Как это защищать

- Три слоя видны по зависимостям: `domain` не импортирует `androidx.room` и `android.net.Uri`,
  `data` реализует интерфейсы `domain`, `presentation` знает только модели и интерфейсы.
- MVVM виден по потоку: UI подписан на состояние, ViewModel его меняет, репозиторий отдаёт `Flow` из Room.
- Фоновая автообработка — отдельная точка входа (`FolderScanWorker`), но бизнес-логика одна:
  `RecordingProcessor` вызывают и экран, и воркер, а прогресс виден по статусу в БД.
