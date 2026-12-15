package app.gigastt.demo.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import app.gigastt.demo.data.local.entity.CallRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CallRecordDao {

    /** Новые записи сверху; при равенстве дат — по id, чтобы порядок был детерминирован. */
    @Query("SELECT * FROM CALL_RECORD ORDER BY datetime DESC, id DESC")
    fun observeAll(): Flow<List<CallRecordEntity>>

    @Query("SELECT * FROM CALL_RECORD WHERE id = :id")
    fun observeById(id: Long): Flow<CallRecordEntity?>

    @Query("SELECT * FROM CALL_RECORD WHERE id = :id")
    suspend fun findById(id: Long): CallRecordEntity?

    /** Поиск по URI — шаг «проверка регистрации файла» из диаграммы сканирования. */
    @Query("SELECT * FROM CALL_RECORD WHERE file_uri = :fileUri LIMIT 1")
    suspend fun findByUri(fileUri: String): CallRecordEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: CallRecordEntity): Long

    @Update
    suspend fun update(entity: CallRecordEntity)

    @Query("UPDATE CALL_RECORD SET is_favourite = :isFavourite WHERE id = :id")
    suspend fun setFavourite(id: Long, isFavourite: Boolean)

    @Query("UPDATE CALL_RECORD SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("UPDATE CALL_RECORD SET duration = :durationMs WHERE id = :id")
    suspend fun setDuration(id: Long, durationMs: Long)

    @Query("UPDATE CALL_RECORD SET title = :title, datetime = :dateTime, size_bytes = :sizeBytes WHERE id = :id")
    suspend fun updateFileMeta(id: Long, title: String, dateTime: Long, sizeBytes: Long)

    /** Дочерние таблицы уходят каскадом (ON DELETE CASCADE). */
    @Query("DELETE FROM CALL_RECORD WHERE id = :id")
    suspend fun deleteById(id: Long)
}
