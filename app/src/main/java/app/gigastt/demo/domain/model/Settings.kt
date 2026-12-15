package app.gigastt.demo.domain.model

/**
 * Настройки обработки (`AUDIO_SETTINGS` в ER-диаграмме + пара ключей DataStore).
 *
 * `audioDirUri` живёт в DataStore, остальное — тоже там: отдельная строка в БД
 * для единственного набора настроек не нужна, но доменная модель одна.
 */
data class Settings(
    /** `AUDIO_SETTINGS.audio_dir_uri` — выбранная папка с записями. */
    val audioDirUri: String? = null,
    /** `AUDIO_SETTINGS.auto_trinscribe_enabled` — транскрибировать сразу после обнаружения. */
    val autoTranscribeEnabled: Boolean = true,
    /** `AUDIO_SETTINGS.auto_summary_enabled` — строить резюме сразу после расшифровки. */
    val autoSummaryEnabled: Boolean = true,
    /** Пользователь принял согласие на обработку — проходится один раз. */
    val consentAccepted: Boolean = false,
    /** `AUDIO_SETTINGS.created_at` — когда настройки впервые сохранены. */
    val createdAt: Long = 0
) {
    /** Можно ли сразу запускать конвейер без участия пользователя. */
    val canProcessAutomatically: Boolean
        get() = consentAccepted && !audioDirUri.isNullOrBlank()
}
