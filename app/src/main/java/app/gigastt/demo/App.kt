package app.gigastt.demo

import android.app.Application
import androidx.room.Room
import app.gigastt.demo.background.BackgroundScan
import app.gigastt.demo.data.AppDatabase
import app.gigastt.demo.data.AsrEngine
import app.gigastt.demo.data.AudioFileScanner
import app.gigastt.demo.data.FolderSync
import app.gigastt.demo.data.LlmSummarizer
import app.gigastt.demo.data.ModelDownloader
import app.gigastt.demo.data.RecordingRepositoryImpl
import app.gigastt.demo.data.SettingsRepositoryImpl
import app.gigastt.demo.domain.RecordingProcessor
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Точка входа процесса и ручной DI: зависимости создаются один раз и нужны и экранам, и фоновому воркеру. */
class App : Application() {

    private val database by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, "call2summary.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val recordings: RecordingRepository by lazy { RecordingRepositoryImpl(database) }
    val settings: SettingsRepository by lazy { SettingsRepositoryImpl(this) }
    val scanner by lazy { AudioFileScanner(this) }
    val folderSync by lazy { FolderSync(scanner, recordings) }
    val downloader by lazy { ModelDownloader(this) }
    val processor by lazy { RecordingProcessor(recordings, AsrEngine(this), LlmSummarizer(this)) }

    override fun onCreate() {
        super.onCreate()
        deleteDatabase("gigastt.db")
        CoroutineScope(Dispatchers.IO).launch { recordings.resetProcessing() }
        BackgroundScan.schedule(this)
    }
}

