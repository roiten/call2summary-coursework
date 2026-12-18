# Детальная диаграмма: слой данных

Показаны классы слоя `data` и их связи с базой, файловой системой и нативными движками.
Маппинг Entity ⇄ модель спрятан в репозитории, поэтому отдельного класса-маппера нет.
Вспомогательные приватные методы (копирование файла во кэш, разбор JSON, проверка размера)
опущены.

```mermaid
classDiagram
    direction TB

    class RecordingRepositoryImpl {
        <<реализация RecordingRepository>>
        db AppDatabase
    }
    class SettingsRepositoryImpl {
        <<реализация SettingsRepository>>
        prefs SharedPreferences
        autoTranscribeEnabledAt() Long
    }
    class AppDatabase {
        <<RoomDatabase>>
        recordingDao() RecordingDao
    }
    class RecordingDao {
        <<DAO>>
        observeAll() Flow
        observeOne(id) Flow
        get(id) · findByUri(uri)
        insert(entity) · updateMeta(id, ...)
        setFavourite(id, v) · setStatus(id, s)
        segmentCount(id)
        insertSegments(list) · deleteSegments(id)
        saveSummary(entity)
        delete(id) · resetProcessing()
    }
    class RecordingEntity {
        <<table recordings>>
        id · title · fileUri
        date · duration
        isFavourite · status
    }
    class SegmentEntity {
        <<table segments>>
        id · recordingId
        startMs · endMs · speaker · text
    }
    class SummaryEntity {
        <<table summaries>>
        recordingId · text
    }
    class AudioFileScanner {
        <<SAF>>
        scan(treeUri) AudioFolder
    }
    class FolderSync {
        <<регистрация файлов>>
        sync(folder) AudioFolder
        belongs(fileUri, folder) Boolean
    }
    class AsrEngine {
        <<SpeechRecognizer, gigastt-uniffi>>
        transcribe(fileUri) List~TranscriptSegment~
    }
    class LlmEngine {
        <<llama.cpp через LlamaBridge>>
        generate(ctx, prompt, maxTokens) String
        contextTokens(ctx) Int
        release()
    }
    class LlmSummarizer {
        <<Summarizer>>
        summarize(segments) String
    }
    class ModelDownloader {
        <<загрузка весов>>
        speechReady() · llmReady() · allReady()
        downloadAll(onProgress)
    }
    class ModelStore {
        <<веса распознавания>>
        isReady(ctx)
        download(ctx, onProgress)
    }
    class LlmStore {
        <<веса LLM, GGUF>>
        isReady(ctx)
        download(ctx, onProgress)
    }

    RecordingRepositoryImpl ..|> RecordingRepository
    SettingsRepositoryImpl ..|> SettingsRepository
    AsrEngine ..|> SpeechRecognizer
    LlmSummarizer ..|> Summarizer

    RecordingRepositoryImpl --> AppDatabase
    AppDatabase --> RecordingDao
    RecordingDao --> RecordingEntity
    RecordingDao --> SegmentEntity
    RecordingDao --> SummaryEntity
    SegmentEntity --> RecordingEntity : FK, каскадное удаление
    SummaryEntity --> RecordingEntity : FK, каскадное удаление

    FolderSync --> AudioFileScanner
    FolderSync --> RecordingRepository : регистрирует новые записи
    LlmSummarizer --> LlmEngine
    ModelDownloader --> ModelStore
    ModelDownloader --> LlmStore
    AsrEngine ..> ModelStore : путь к весам
    LlmEngine ..> LlmStore : путь к GGUF-файлу
```

Пунктирные стрелки к `ModelStore` и `LlmStore` — это обращение за путём к файлам весов
в хранилище приложения; загрузкой из сети занимается только `ModelDownloader`.

Промпт резюме и бюджет контекста лежат рядом со слоем: `SummaryPrompts` собирает запрос
в формате ChatML по сегментам, `LlmBudget` считает, сколько символов расшифровки
помещается в окно модели при данном объёме оперативной памяти.
