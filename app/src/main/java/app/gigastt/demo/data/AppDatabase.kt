package app.gigastt.demo.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recordings", indices = [Index(value = ["fileUri"], unique = true)])
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileUri: String,
    val date: Long,
    val duration: Long,
    val isFavourite: Boolean,
    val status: String
)

@Entity(
    tableName = "segments",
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
    tableName = "summaries",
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

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    fun observeOne(id: Long): Flow<RecordingEntity?>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun get(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE fileUri = :uri")
    suspend fun findByUri(uri: String): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(recording: RecordingEntity): Long

    @Query("UPDATE recordings SET title = :title, date = :date, duration = :duration WHERE id = :id")
    suspend fun updateMeta(id: Long, title: String, date: Long, duration: Long)

    @Query("UPDATE recordings SET isFavourite = :value WHERE id = :id")
    suspend fun setFavourite(id: Long, value: Boolean)

    @Query("UPDATE recordings SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM segments WHERE recordingId = :id ORDER BY startMs, id")
    fun observeSegments(id: Long): Flow<List<SegmentEntity>>

    @Query("SELECT COUNT(*) FROM segments WHERE recordingId = :id")
    suspend fun segmentCount(id: Long): Int

    @Query("DELETE FROM segments WHERE recordingId = :id")
    suspend fun deleteSegments(id: Long)

    @Insert
    suspend fun insertSegments(segments: List<SegmentEntity>)

    @Query("SELECT * FROM summaries WHERE recordingId = :id")
    fun observeSummary(id: Long): Flow<SummaryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSummary(summary: SummaryEntity)

    @Query("UPDATE recordings SET status = CASE WHEN (SELECT COUNT(*) FROM segments WHERE recordingId = recordings.id) > 0 THEN 'DONE' ELSE 'NEW' END WHERE status = 'PROCESSING'")
    suspend fun resetProcessing()
}

@Database(
    entities = [RecordingEntity::class, SegmentEntity::class, SummaryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
}
