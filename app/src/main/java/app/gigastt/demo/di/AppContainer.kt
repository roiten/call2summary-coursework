package app.gigastt.demo.di

import android.content.Context
import app.gigastt.demo.data.local.GigaSttDatabase
import app.gigastt.demo.data.repository.RoomRecordingRepository
import app.gigastt.demo.data.settings.DataStoreSettingsRepository
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository
import app.gigastt.demo.domain.usecase.BuildSummaryUseCase
import app.gigastt.demo.domain.usecase.DeleteRecordingUseCase
import app.gigastt.demo.domain.usecase.ObserveRecordingDetailsUseCase
import app.gigastt.demo.domain.usecase.ObserveRecordingsUseCase
import app.gigastt.demo.domain.usecase.ProcessRecordingUseCase
import app.gigastt.demo.domain.usecase.ScanRecordingsUseCase
import app.gigastt.demo.domain.usecase.ToggleFavouriteUseCase

/**
 * Ручной DI-контейнер уровня приложения (без Hilt — проект маленький).
 *
 * Собирает слои в одном месте: presentation получает отсюда use-case-ы и не
 * знает ни о Room, ни о DataStore. Реализации репозиториев — единственные
 * места, где слои данных касаются фреймворка.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    // --- data ---
    private val database: GigaSttDatabase by lazy { GigaSttDatabase.get(appContext) }

    val recordings: RecordingRepository by lazy { RoomRecordingRepository(database) }

    val settings: SettingsRepository by lazy { DataStoreSettingsRepository(appContext) }

    // --- domain ---
    val observeRecordings by lazy { ObserveRecordingsUseCase(recordings) }

    val observeRecordingDetails by lazy { ObserveRecordingDetailsUseCase(recordings) }

    val scanRecordings by lazy { ScanRecordingsUseCase(recordings, settings) }

    val processRecording by lazy { ProcessRecordingUseCase(recordings) }

    /**
     * Резюме длинного разговора: чанкование + rolling summary + перепроверка.
     * Движок (llama.cpp) подставляется вызывающей стороной.
     *
     * Размер фрагмента зависит от ОЗУ устройства: на 4 ГБ контекст
     * урезается, и фрагменты должны быть мельче, иначе промпт не влезет.
     */
    val buildSummary by lazy {
        val ramMb = runCatching {
            val am = appContext.getSystemService(android.app.ActivityManager::class.java)
            val info = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            (info.totalMem / (1024 * 1024)).toInt()
        }.getOrDefault(4_096)
        val contextTokens = app.gigastt.demo.domain.summarizer.LlmBudget.contextTokens(ramMb)
        val chunkTokens = app.gigastt.demo.domain.summarizer.LlmBudget.chunkTokens(contextTokens)
        BuildSummaryUseCase(app.gigastt.demo.domain.summarizer.TranscriptChunker(maxTokens = chunkTokens))
    }

    val toggleFavourite by lazy { ToggleFavouriteUseCase(recordings) }

    val deleteRecording by lazy { DeleteRecordingUseCase(recordings) }

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        /** Один контейнер на процесс: база и DataStore тоже должны быть в одном экземпляре. */
        fun get(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context).also { instance = it }
            }
    }
}
