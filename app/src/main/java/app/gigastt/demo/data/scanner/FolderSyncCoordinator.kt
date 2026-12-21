package app.gigastt.demo.data.scanner

import android.net.Uri
import app.gigastt.demo.background.ProcessingScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class FolderSyncSnapshot(
    val folderUri: Uri? = null,
    val folderName: String = "",
    val fileCount: Int = 0,
    val loading: Boolean = false,
    val error: Throwable? = null
)

/**
 * Сериализует синхронизации SAF-папки (сервис наблюдения, ручное обновление)
 * и после регистрации новых файлов передаёт их в очередь WorkManager.
 */
class FolderSyncCoordinator(
    private val folderSync: FolderSync,
    private val scheduler: ProcessingScheduler
) {

    private val mutex = Mutex()
    private val _state = MutableStateFlow(FolderSyncSnapshot())
    val state: StateFlow<FolderSyncSnapshot> = _state.asStateFlow()

    suspend fun sync(treeUri: Uri): SyncResult? = mutex.withLock {
        _state.update { it.copy(folderUri = treeUri, loading = true, error = null) }
        try {
            val result = withContext(Dispatchers.IO) { folderSync.sync(treeUri) }
            _state.update {
                it.copy(
                    folderName = result.folder.name,
                    fileCount = result.folder.files.size,
                    loading = false,
                    error = null
                )
            }
            scheduler.enqueueNewRecordings(result.newRecordings)
            result
        } catch (cancelled: CancellationException) {
            _state.update { it.copy(loading = false) }
            throw cancelled
        } catch (error: Throwable) {
            _state.update { it.copy(loading = false, error = error) }
            throw error
        }
    }
}
