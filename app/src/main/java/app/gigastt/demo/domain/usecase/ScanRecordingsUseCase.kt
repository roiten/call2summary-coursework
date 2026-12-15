package app.gigastt.demo.domain.usecase

import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.repository.RecordingRepository
import app.gigastt.demo.domain.repository.SettingsRepository

/**
 * Регистрация аудиофайлов, найденных в выбранной папке
 * (sequence-диаграмма «Обнаружение новых аудиозаписей»).
 *
 * Шаги ровно как на диаграмме: проверить наличие записи по URI → если нет,
 * зарегистрировать. Уже известные файлы повторно не добавляются, но их метаданные
 * (название, дата, размер) обновляются — файл мог быть переименован.
 */
class ScanRecordingsUseCase(
    private val recordings: RecordingRepository,
    private val settings: SettingsRepository
) {
    /**
     * @param scanned файлы, прочитанные из SAF.
     * @return только что зарегистрированные записи (для постановки в очередь обработки).
     */
    suspend operator fun invoke(scanned: List<Recording>): ScanResult {
        val settingsSnapshot = settings.current()
        // Папка не выбрана — сканировать нечего (ветка «Папка не выбрана» на диаграмме).
        if (settingsSnapshot.audioDirUri.isNullOrBlank()) return ScanResult(emptyList(), 0)

        val added = mutableListOf<Recording>()
        var updated = 0
        for (file in scanned) {
            val existing = recordings.findByUri(file.fileUri)
            val saved = recordings.upsertScanned(file)
            if (existing == null) added += saved else updated++
        }
        return ScanResult(added, updated)
    }

    data class ScanResult(
        val added: List<Recording>,
        val updatedCount: Int
    ) {
        val hasChanges: Boolean get() = added.isNotEmpty() || updatedCount > 0
    }
}
