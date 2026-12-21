package app.gigastt.demo.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import app.gigastt.demo.domain.model.RecordingStatus
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "recording",
    indices = [Index(value = ["fileUri"], unique = true)]
)
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileUri: String,
    val date: Long,
    val duration: Long,
    val isFavourite: Boolean = false,
    val status: Int = RecordingStatus.NEW
)

@Entity(
    tableName = "segment",
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("recordingId")]
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordingId: Long,
    val startMs: Long,
    val endMs: Long,
    val speaker: Int,
    val text: String
)

@Entity(
    tableName = "summary",
    foreignKeys = [
        ForeignKey(
            entity = RecordingEntity::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SummaryEntity(
    @PrimaryKey val recordingId: Long,
    val text: String
)

/** Запись вместе с коротким текстом для списка. */
data class RecordingWithPreview(
    @Embedded val recording: RecordingEntity,
    @ColumnInfo(name = "summaryPreview") val summaryPreview: String?,
    @ColumnInfo(name = "segmentPreview") val segmentPreview: String?
)

@Dao
interface RecordingDao {

    @Query("SELECT * FROM recording ORDER BY date DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query(
        """
        SELECT r.*,
            (SELECT text FROM summary WHERE recordingId = r.id) AS summaryPreview,
            (SELECT text FROM segment WHERE recordingId = r.id ORDER BY startMs LIMIT 1) AS segmentPreview
        FROM recording r
        ORDER BY r.date DESC
        """
    )
    fun observeAllWithPreview(): Flow<List<RecordingWithPreview>>

    @Query("SELECT * FROM recording WHERE id = :id")
    fun observeOne(id: Long): Flow<RecordingEntity?>

    @Query("SELECT * FROM recording WHERE id = :id")
    suspend fun get(id: Long): RecordingEntity?

    @Query("SELECT * FROM recording WHERE fileUri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(recording: RecordingEntity): Long

    @Query("UPDATE recording SET title = :title, date = :date, duration = :duration WHERE id = :id")
    suspend fun updateMeta(id: Long, title: String, date: Long, duration: Long)

    @Query("UPDATE recording SET duration = :duration WHERE id = :id")
    suspend fun updateDuration(id: Long, duration: Long)

    @Query("UPDATE recording SET isFavourite = :value WHERE id = :id")
    suspend fun setFavourite(id: Long, value: Boolean)

    @Query("UPDATE recording SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: Int)

    @Query("UPDATE recording SET status = 0 WHERE status = 1")
    suspend fun resetProcessing()

    @Query("UPDATE recording SET status = 0")
    suspend fun resetAllStatuses()

    @Query("DELETE FROM recording WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM segment WHERE recordingId = :recordingId ORDER BY startMs ASC, id ASC")
    fun observeSegments(recordingId: Long): Flow<List<SegmentEntity>>

    @Query("SELECT * FROM segment WHERE recordingId = :recordingId ORDER BY startMs ASC, id ASC")
    suspend fun getSegments(recordingId: Long): List<SegmentEntity>

    @Query("SELECT COUNT(*) FROM segment WHERE recordingId = :recordingId")
    suspend fun segmentCount(recordingId: Long): Int

    @Query("DELETE FROM segment WHERE recordingId = :recordingId")
    suspend fun deleteSegments(recordingId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SegmentEntity>)

    @Query("DELETE FROM segment")
    suspend fun deleteAllSegments()

    @Query("SELECT * FROM summary WHERE recordingId = :recordingId")
    fun observeSummary(recordingId: Long): Flow<SummaryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSummary(summary: SummaryEntity)

    @Query("DELETE FROM summary WHERE recordingId = :recordingId")
    suspend fun deleteSummary(recordingId: Long)

    @Query("DELETE FROM summary")
    suspend fun deleteAllSummaries()

    @Transaction
    suspend fun replaceSegments(recordingId: Long, segments: List<SegmentEntity>) {
        deleteSegments(recordingId)
        insertSegments(segments)
    }

    /** Удаляет только результаты обработки одной записи, сама запись и статус NEW остаются. */
    @Transaction
    suspend fun clearRecordingResults(recordingId: Long) {
        deleteSegments(recordingId)
        deleteSummary(recordingId)
        setStatus(recordingId, RecordingStatus.NEW)
    }

    @Transaction
    suspend fun clearResults() {
        deleteAllSummaries()
        deleteAllSegments()
        resetAllStatuses()
    }
}

@Database(
    entities = [RecordingEntity::class, SegmentEntity::class, SummaryEntity::class],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao

    companion object {
        const val NAME = "gigastt.db"
    }
}
