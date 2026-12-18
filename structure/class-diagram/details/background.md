# Детальная диаграмма: фоновая обработка

Второй вход в приложение помимо экранов: периодическая задача WorkManager, которая
находит новые файлы в выбранной папке и запускает автообработку, пока приложение закрыто.

```mermaid
classDiagram
    direction TB

    class App {
        <<Application>>
        onCreate()
    }
    class BackgroundScan {
        <<планировщик>>
        schedule(context)
        runNow(context)
    }
    class FolderScanWorker {
        <<CoroutineWorker>>
        doWork() Result
    }
    class FolderObserver {
        <<ContentObserver>>
        observe(context, treeUri) Flow~Unit~
    }
    class MainViewModel {
        <<presentation>>
        knownFileUris Set~String~
    }
    class FolderSync {
        <<сканирование папки>>
    }
    class RecordingProcessor {
        <<домен, сценарий обработки>>
    }
    class SettingsRepository {
        <<интерфейс домена>>
        autoTranscribeEnabledAt() Long
    }
    class RecordingRepository {
        <<интерфейс домена>>
    }
    class ModelDownloader {
        <<проверка готовности весов>>
    }

    App --> BackgroundScan : schedule() при запуске процесса
    BackgroundScan --> FolderScanWorker : периодическая задача, 15 минут
    BackgroundScan --> FolderScanWorker : внеочередной запуск
    FolderScanWorker --> SettingsRepository : согласие, папка, авторасшифровка
    FolderScanWorker --> FolderSync : сканирует выбранную папку
    FolderSync --> RecordingRepository : регистрирует новые записи
    FolderScanWorker --> ModelDownloader : модели готовы
    FolderScanWorker --> RecordingRepository : отбирает записи со статусом NEW
    FolderScanWorker --> RecordingProcessor : обрабатывает каждую запись

    MainViewModel --> FolderObserver : подписка, пока приложение открыто
    FolderObserver --> FolderSync : изменение папки → досканирование
```

Порядок работы задачи: нет согласия или папки — завершиться без ошибки; просканировать
папку и зарегистрировать новые файлы; авторасшифровка выключена или модели не готовы —
остановиться; иначе взять из базы записи выбранной папки со статусом NEW без расшифровки
и датой не ранее момента последнего включения авторасшифровки
(`SettingsRepository.autoTranscribeEnabledAt`) и передать каждую в `RecordingProcessor`.
Это отделяет файлы, уже лежавшие в папке до включения галочки, от реально новых.
На время обработки задача поднимает службу переднего плана типа dataSync с уведомлением.
Статус записи в базе остаётся единственным источником сведений о ходе обработки, поэтому
экраны видят те же состояния, что и воркер.

Пока приложение открыто, дополнительно работает подписка `FolderObserver`
(`ContentObserver` на список документов SAF-дерева с `notifyForDescendants`).
Она срабатывает сразу после появления файла, а не раз в 15 минут. `MainViewModel`
хранит снимок URI известных файлов (`knownFileUris`): при уведомлении он досканирует
папку и запускает автообработку только для разницы между свежим списком и снимком.
Смена папки или повторная синхронизация обновляет снимок, поэтому существующие файлы
в очередь не попадают.
