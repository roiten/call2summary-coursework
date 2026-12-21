package app.gigastt.demo.data.scanner

import android.net.Uri
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.repository.RecordingRepository

data class SyncResult(
    val folder: AudioFolder,
    val newRecordings: List<Recording>
)

/**
 * Сканирует выбранную папку и регистрирует новые аудиофайлы в БД.
 * Уже известные файлы не дублируются (уникальность по fileUri).
 */
class FolderSync(
    private val scanner: AudioFileScanner,
    private val recordings: RecordingRepository
) {
    suspend fun sync(treeUri: Uri): SyncResult {
        val folder = scanner.scan(treeUri)
        val created = ArrayList<Recording>()
        for (file in folder.files) {
            val existing = recordings.findByUri(file.uri)
            if (existing != null) continue
            val title = file.name
                .substringBeforeLast('.', file.name)
                .replace('_', ' ')
                .trim()
                .ifBlank { file.name }
            val candidate = Recording(
                id = 0,
                title = title,
                fileUri = file.uri,
                date = file.modifiedAt,
                duration = 0,
                isFavourite = false,
                status = RecordingStatus.NEW
            )
            val id = recordings.save(candidate)
            val saved = recordings.get(id)
            if (saved != null) created += saved
        }
        return SyncResult(folder = folder, newRecordings = created)
    }
}
