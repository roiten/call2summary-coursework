# Детальная диаграмма: слой представления и экраны

Только классы и их связи. Поля состояния показаны одной строкой, стандартные геттеры
и приватные вспомогательные методы опущены.

```mermaid
classDiagram
    direction TB

    class MainActivity {
        <<Activity>>
    }
    class App {
        <<Application, ручной DI>>
    }
    class AppViewModelFactory {
        <<Factory>>
    }
    class MainViewModel {
        <<ViewModel>>
        state ListUiState
        knownFileUris Set~String~
    }
    class DetailViewModel {
        <<ViewModel>>
        state StateFlow~DetailUiState~
        streamingSummary MutableStateFlow~String~
    }
    class ListUiState {
        screen · recordings
        folderUri · loading · error
        autoTranscribe · autoSummary
        modelsReady · llmReady
        downloading · downloadProgress
    }
    class DetailUiState {
        recording · segments · summary
        busy · error
        isTranscribing()
        isSummarizing()
    }
    class Screen {
        <<sealed>>
        Onboarding(Step)
        Recordings
        Favourites
        Settings
        Detail(id)
    }
    class MainTab {
        <<enum>>
    }

    MainActivity --> AppViewModelFactory : создаёт ViewModel
    MainActivity --> MainViewModel : показывает состояние
    MainActivity --> App : берёт зависимости
    AppViewModelFactory ..> App : берёт зависимости
    AppViewModelFactory ..> MainViewModel : создаёт
    AppViewModelFactory ..> DetailViewModel : создаёт
    MainViewModel --> ListUiState : держит
    DetailViewModel --> DetailUiState : держит
    ListUiState --> Screen : поле screen
    ListUiState --> Recording : список записей
    DetailUiState --> Recording
    DetailUiState --> TranscriptSegment
    DetailUiState --> Summary
```

Компоновка экранов в коде: корневой композабл `Call2SummaryApp` выбирает экран по `Screen`
через `when`; экраны списка, избранного и настроек живут в `RecordingsScreens.kt`,
карточка записи — в `RecordingDetailScreen.kt`, виджеты (заголовок-герой, лента недели,
строки записей, плавающее меню) — в `ui/Components.kt` и `ui/Format.kt`.
Экраны читают `ListUiState` и `DetailUiState`, а колбэки передают в ViewModel.
