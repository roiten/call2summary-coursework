# Детальная диаграмма: слой домена

Модели показаны с полями, потому что они и есть предмет слоя; интерфейсы — с сигнатурами.
Геттеры, конструкторы и приватные методы опущены.

```mermaid
classDiagram
    direction TB

    class Recording {
        <<модель>>
        id Long
        title String
        fileUri String
        date Long
        duration Long
        isFavourite Boolean
        status Status
    }
    class Status {
        <<enum>>
        NEW
        PROCESSING
        DONE
        FAILED
    }
    class TranscriptSegment {
        <<модель>>
        startMs Long
        endMs Long
        speaker Int
        text String
    }
    class Summary {
        <<модель>>
        text String
    }
    class AppSettings {
        <<модель>>
        folderUri String
        autoTranscribe Boolean
        autoSummary Boolean
        consentAccepted Boolean
    }

    class RecordingRepository {
        <<interface>>
        observeAll() Flow~List~Recording~~
        observeOne(id) Flow~Recording~
        observeSegments(id) Flow~List~TranscriptSegment~~
        observeSummary(id) Flow~Summary~
        save(recording) Long
        get(id) Recording
        setFavourite(id, value)
        setStatus(id, status)
        hasSegments(id) Boolean
        saveSegments(id, segments)
        saveSummary(id, text)
        delete(id)
        resetProcessing()
    }
    class SettingsRepository {
        <<interface>>
        get() AppSettings
        setFolder(uri)
        setAutoTranscribe(value)
        setAutoSummary(value)
        setConsent(value)
        autoTranscribeEnabledAt() Long
    }
    class SpeechRecognizer {
        <<interface>>
        transcribe(fileUri) List~TranscriptSegment~
    }
    class Summarizer {
        <<interface>>
        summarize(segments) String
    }

    class RecordingProcessor {
        <<сценарий обработки>>
        process(id, withSummary) Throwable
        summarize(id, segments)
        cancel(id)
        isRunning(id) Boolean
    }

    Recording --> Status
    RecordingProcessor --> RecordingRepository : пишет статусы, сегменты, резюме
    RecordingProcessor --> SpeechRecognizer : расшифровывает
    RecordingProcessor --> Summarizer : строит резюме
    RecordingRepository ..> Recording
    RecordingRepository ..> TranscriptSegment
    RecordingRepository ..> Summary
    SettingsRepository ..> AppSettings
```

Ключевое свойство слоя: он не импортирует ни `androidx.room`, ни `android.net.Uri`,
ни JNI. Всё платформенное приходит через интерфейсы, которые реализует слой данных.
`RecordingProcessor` — единственный класс со сценарной логикой: «перевести запись в
PROCESSING, распознать, сохранить сегменты, при включённой настройке построить резюме,
выставить DONE или FAILED». Его вызывают экран записи и фоновая задача, поэтому правила
статусов не дублируются.
