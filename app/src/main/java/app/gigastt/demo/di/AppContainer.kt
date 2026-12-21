package app.gigastt.demo.di

import android.app.Application
import androidx.room.Room
import app.gigastt.demo.background.ProcessingScheduler
import app.gigastt.demo.data.download.ModelDownloader
import app.gigastt.demo.data.local.AppDatabase
import app.gigastt.demo.data.processing.ProcessingStateStore
import app.gigastt.demo.data.repository.RecordingRepositoryImpl
import app.gigastt.demo.data.scanner.AudioFileScanner
import app.gigastt.demo.data.scanner.FolderSync
import app.gigastt.demo.data.scanner.FolderSyncCoordinator
import app.gigastt.demo.data.service.AsrEngine
import app.gigastt.demo.data.service.LlmSummarizer
import app.gigastt.demo.data.settings.SettingsRepositoryImpl
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository
import app.gigastt.demo.domain.usecase.RecordingProcessor

/** Ручной DI-контейнер: создаёт зависимости один раз на процесс. */
class AppContainer(private val app: Application) {

    val database: AppDatabase by lazy {
        Room.databaseBuilder(app, AppDatabase::class.java, AppDatabase.NAME)
            .fallbackToDestructiveMigration()
            .build()
    }

    val recordings: RecordingRepository by lazy {
        RecordingRepositoryImpl(database)
    }

    val settings: SettingsRepository by lazy {
        SettingsRepositoryImpl(app)
    }

    val scanner: AudioFileScanner by lazy {
        AudioFileScanner(app)
    }

    val folderSync: FolderSync by lazy {
        FolderSync(scanner, recordings)
    }

    val downloader: ModelDownloader by lazy {
        ModelDownloader(app)
    }

    val processingState: ProcessingStateStore by lazy {
        ProcessingStateStore(app)
    }

    val processingScheduler: ProcessingScheduler by lazy {
        ProcessingScheduler(
            context = app,
            settings = settings,
            downloader = downloader,
            stateStore = processingState
        )
    }

    val folderSyncCoordinator: FolderSyncCoordinator by lazy {
        FolderSyncCoordinator(folderSync, processingScheduler)
    }

    val processor: RecordingProcessor by lazy {
        RecordingProcessor(
            recordings = recordings,
            recognizer = AsrEngine(app),
            summarizer = LlmSummarizer(app)
        )
    }
}
