# C4 — уровень 3: компоненты приложения

Компоненты соответствуют пакетам и классам кода в `app/src/main/java/app/gigastt/demo`
(см. также `class-diagram-mvp.md`). Ровно то, что есть, без запланированных расширений.

```mermaid
C4Component
title Компонентная диаграмма приложения Call2Summary

Container_Boundary(app, "Приложение Call2Summary") {

    Component(core, "App + AppViewModelFactory", "Application, ручной DI", "Создаёт зависимости один раз и раздаёт их экранам и фоновому воркеру")

    Component(mainActivity, "MainActivity", "Activity", "Точка входа интерфейса, запрос папки и уведомлений")

    Component(mainVm, "MainViewModel", "ViewModel", "Список записей, онбординг, настройки, избранное, удаление")

    Component(detailVm, "DetailViewModel", "ViewModel", "Карточка записи: расшифровка, резюме, отмена")

    Component(screens, "Экраны Compose", "Jetpack Compose, Material 3", "Онбординг, список с календарём-лентой, избранное, настройки, карточка записи")

    Component(processor, "RecordingProcessor", "Домен", "Сценарий «расшифровать и, если включено, составить резюме»; ведёт статусы записи")

    Component(repoIface, "RecordingRepository", "Интерфейс домена", "")
    Component(settingsIface, "SettingsRepository", "Интерфейс домена", "")
    Component(asrIface, "SpeechRecognizer", "Интерфейс домена", "")
    Component(sumIface, "Summarizer", "Интерфейс домена", "")

    Component(repoImpl, "RecordingRepositoryImpl", "Слой данных", "Маппинг сущностей Room в модели домена")
    Component(settingsImpl, "SettingsRepositoryImpl", "Слой данных", "Чтение и запись SharedPreferences")
    Component(database, "AppDatabase + RecordingDao", "Room", "Три таблицы, каскадное удаление")
    Component(scanner, "AudioFileScanner + FolderSync", "Слой данных, SAF", "Чтение выбранной папки и регистрация новых файлов")
    Component(asrEngine, "AsrEngine", "Обёртка gigastt через uniffi", "Копирование файла во кэш, распознавание, склейка слов в реплики")
    Component(llmEngine, "LlmEngine + LlamaBridge", "Обёртка llama.cpp через JNI", "Загрузка GGUF, генерация токенов")
    Component(summarizer, "LlmSummarizer + SummaryPrompts", "Слой данных", "Сборка промпта ChatML и вызов движка")
    Component(downloader, "ModelDownloader + ModelStore + LlmStore", "Слой данных", "Параллельная загрузка весов с докачкой")
    Component(background, "BackgroundScan + FolderScanWorker", "WorkManager", "Периодическая проверка папки и фоновая автообработка")
}

Rel(mainActivity, core, "Получает ViewModel через фабрику")
Rel(mainActivity, screens, "Показывает интерфейс")
Rel(screens, mainVm, "Читает состояние списка")
Rel(screens, detailVm, "Читает состояние карточки записи")
Rel(mainVm, repoIface, "Читает записи и меняет избранное, статусы, удаления")
Rel(mainVm, settingsIface, "Читает и меняет настройки")
Rel(mainVm, scanner, "Обновляет список по запросу пользователя")
Rel(mainVm, downloader, "Запускает загрузку моделей")
Rel(mainVm, background, "Просит внеочередную проверку папки")
Rel(detailVm, repoIface, "Наблюдает запись, сегменты, резюме")
Rel(detailVm, processor, "Запускает обработку и отменяет её")
Rel(processor, repoIface, "Сохраняет сегменты, резюме и статусы")
Rel(processor, asrIface, "Распознаёт файл")
Rel(processor, sumIface, "Строит резюме по сегментам")
Rel(background, scanner, "Сканирует папку")
Rel(background, processor, "Обрабатывает новые записи при включённой авторасшифровке")
Rel(background, settingsIface, "Проверяет согласие и настройки")

Rel_D(repoImpl, repoIface, "реализует")
Rel_D(settingsImpl, settingsIface, "реализует")
Rel_D(asrEngine, asrIface, "реализует")
Rel_D(summarizer, sumIface, "реализует")

Rel(repoImpl, database, "Работает через DAO")
Rel(scanner, repoIface, "Регистрирует новые записи")
Rel(asrEngine, llmEngine, "Не взаимодействует, модели работают поочерёдно")
Rel(summarizer, llmEngine, "Генерирует ответ")
Rel(core, repoImpl, "Создаёт")
Rel(core, settingsImpl, "Создаёт")
Rel(core, processor, "Создаёт")
```

Замечания к уровню:

- слой домена не знает про Room, SAF и JNI — все платформенные детали спрятаны
  в реализациях на границе с данными; это видно по направлению связей интерфейсов;
- `AsrEngine` и `LlmEngine` показаны отдельными компонентами: они обращаются к разным
  нативным библиотекам и никогда не загружаются одновременно.
