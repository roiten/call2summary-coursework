package app.gigastt.demo.data.processing

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.processingStateDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "processing_state"
)

/**
 * Хранит монотонные метки отмены фоновых задач обработки.
 * Нужна, чтобы уже поставленные в цепочку WorkManager задачи для удалённой
 * обработки/записи не запустились после своей очереди, при этом не отменяя
 * всю цепочку WorkManager (отмена одной задачи сломала бы очередь остальных).
 */
class ProcessingStateStore(context: Context) {

    private val dataStore = context.applicationContext.processingStateDataStore

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    /** Уникальная возрастающая метка времени запроса. */
    suspend fun nextRequestTimestamp(): Long {
        var result = 0L
        dataStore.edit { prefs ->
            val last = prefs[LAST_TIMESTAMP] ?: 0L
            val now = maxOf(System.currentTimeMillis(), last + 1L)
            prefs[LAST_TIMESTAMP] = now
            result = now
        }
        return result
    }

    /** Помечает все ранее поставленные задачи записи отменёнными. */
    suspend fun markCancelled(recordingId: Long) {
        val timestamp = nextRequestTimestamp()
        dataStore.edit { prefs ->
            prefs[cancelKey(recordingId)] = timestamp
        }
    }

    /** Помечает все ранее поставленные задачи отменёнными. */
    suspend fun markAllCancelled() {
        val timestamp = nextRequestTimestamp()
        dataStore.edit { prefs ->
            prefs[CANCEL_ALL] = timestamp
        }
    }

    suspend fun isCancelled(recordingId: Long, requestedAt: Long): Boolean {
        if (requestedAt <= 0L) return false
        val prefs = safeData.first()
        val all = prefs[CANCEL_ALL] ?: 0L
        val single = prefs[cancelKey(recordingId)] ?: 0L
        return maxOf(all, single) > requestedAt
    }

    private fun cancelKey(recordingId: Long) = longPreferencesKey("cancel_before_$recordingId")

    private companion object {
        val LAST_TIMESTAMP = longPreferencesKey("last_request_timestamp")
        val CANCEL_ALL = longPreferencesKey("cancel_before_all")
    }
}
