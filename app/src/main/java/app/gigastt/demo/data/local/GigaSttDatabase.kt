package app.gigastt.demo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import app.gigastt.demo.data.local.dao.CallRecordDao
import app.gigastt.demo.data.local.dao.SummaryDao
import app.gigastt.demo.data.local.dao.TranscriptionDao
import app.gigastt.demo.data.local.entity.CallRecordEntity
import app.gigastt.demo.data.local.entity.SpeakerEntity
import app.gigastt.demo.data.local.entity.SummaryEntity
import app.gigastt.demo.data.local.entity.TranscriptionEntity
import app.gigastt.demo.data.local.entity.TranscriptionSegmentEntity

/**
 * Локальная база приложения. Схема соответствует `structure/database/er-diagram.md`.
 *
 * `AUDIO_SETTINGS` намеренно не здесь: единственный набор настроек хранится
 * в DataStore (см. [app.gigastt.demo.data.settings.DataStoreSettingsRepository]).
 */
@Database(
    entities = [
        CallRecordEntity::class,
        TranscriptionEntity::class,
        TranscriptionSegmentEntity::class,
        SpeakerEntity::class,
        SummaryEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class GigaSttDatabase : RoomDatabase() {

    abstract fun callRecordDao(): CallRecordDao

    abstract fun transcriptionDao(): TranscriptionDao

    abstract fun summaryDao(): SummaryDao

    companion object {
        private const val NAME = "gigastt.db"

        @Volatile
        private var instance: GigaSttDatabase? = null

        /**
         * Один экземпляр на процесс: Room-база потокобезопасна, а повторное
         * открытие файла на каждую ViewModel/Worker не нужно.
         */
        fun get(context: Context): GigaSttDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): GigaSttDatabase =
            Room.databaseBuilder(context, GigaSttDatabase::class.java, NAME)
                .build()
    }
}
