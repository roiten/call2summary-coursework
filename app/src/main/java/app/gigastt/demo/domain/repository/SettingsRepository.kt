package app.gigastt.demo.domain.repository

import app.gigastt.demo.domain.model.AppSettings

interface SettingsRepository {
    fun get(): AppSettings
    fun setFolder(uri: String?)
    fun setAutoTranscribe(value: Boolean)
    fun setAutoSummary(value: Boolean)
    fun setConsent(value: Boolean)
    /** Момент (ms с epoch), когда авторасшифровка была включена в последний раз.
     *  Файлы с датой регистрации раньше этого момента не обрабатываются фоновым воркером. */
    fun autoTranscribeEnabledAt(): Long
}
