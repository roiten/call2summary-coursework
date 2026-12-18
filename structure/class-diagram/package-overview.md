# Обзорная диаграмма пакетов

Схема показывает только крупные блоки кода и направление зависимостей между ними.
Детализация по каждому блоку — в файлах поддиректории `details/`.

Код живёт в трёх слоях и одной внешней границе:

- **presentation** — Compose-экраны и ViewModel, состояние интерфейса;
- **domain** — модели, интерфейсы репозиториев и сервисов, общий сценарий обработки записи;
- **data** — реализации на Room, SharedPreferences, SAF и обёртках над нативными движками;
- **background** — фоновая задача WorkManager, второй вход в тот же домен.

Зависимости направлены только внутрь: presentation и data знают о domain, но не наоборот.

```mermaid
classDiagram
    direction LR

    class presentation {
        <<пакет app.gigastt.demo.presentation>>
        MainViewModel
        DetailViewModel
        AppViewModelFactory
        ListUiState · DetailUiState
        Screen · MainTab
    }

    class ui {
        <<пакет app.gigastt.demo.ui>>
        Экраны Compose и виджеты
    }

    class root {
        <<пакет app.gigastt.demo>>
        MainActivity
        Call2SummaryApp и экраны
        App · LlmEngine · LlamaBridge
        ModelStore · LlmStore
    }

    class domain {
        <<пакет app.gigastt.demo.domain>>
        Recording · TranscriptSegment · Summary
        AppSettings · Status
        RecordingRepository · SettingsRepository
        SpeechRecognizer · Summarizer
        RecordingProcessor
    }

    class data {
        <<пакет app.gigastt.demo.data>>
        RecordingRepositoryImpl
        SettingsRepositoryImpl
        AppDatabase · RecordingDao · Entity
        AudioFileScanner · FolderSync
        AsrEngine · LlmSummarizer
        ModelDownloader
    }

    class background {
        <<пакет app.gigastt.demo.background>>
        BackgroundScan
        FolderScanWorker
    }

    background --> domain : читает настройки, запускает обработку
    background --> data : сканирует папку, берёт зависимости из App
    presentation --> domain : использует модели, интерфейсы и RecordingProcessor
    presentation --> ui : не зависит
    root --> presentation : создаёт ViewModel и экраны
    root --> domain : точки входа знают модели
    root --> data : LlmEngine, ModelStore, LlmStore живут рядом с JNI
    data --> domain : реализует интерфейсы
    ui --> domain : рисует модели
```

Стрелка «presentation → ui» показана для полноты и на деле означает обратное
(экраны из корневого пакета используют виджеты `ui` и модели `domain`).

## Карта «куда смотреть»

| Блок | Что внутри | Детальная диаграмма |
|---|---|---|
| presentation + ui + root | Экраны, ViewModel, состояние, фабрика | `details/presentation.md` |
| domain | Модели, интерфейсы, RecordingProcessor | `details/domain.md` |
| data | Room, SAF, настройки, обёртки движков | `details/data.md` |
| background | WorkManager-задача фоновой автообработки | `details/background.md` |
