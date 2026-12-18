package app.gigastt.demo.data

import android.net.Uri
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.repository.RecordingRepository

/** Сверяет папку с базой: новые файлы регистрируются со статусом NEW. */
class FolderSync(
    private val scanner: AudioFileScanner,
    private val recordings: RecordingRepository
) {
    suspend fun sync(folder: Uri): AudioFolder {
        val result = scanner.scan(folder)
        result.files.forEach { file ->
            recordings.save(Recording(title = file.name, fileUri = file.uri, date = file.modifiedAt))
        }
        return result
    }

    companion object {
        /** Записи выбранной папки: остальные остаются в базе, но не показываются. */
        fun belongs(fileUri: String, folder: Uri?): Boolean =
            folder != null && fileUri.startsWith(folder.toString() + "/document/")
    }
}
