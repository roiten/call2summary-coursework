package app.gigastt.demo.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.gigastt.demo.data.local.entity.SummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SummaryDao {

    @Query("SELECT * FROM SUMMARY WHERE call_id = :callId LIMIT 1")
    fun observeByCallId(callId: Long): Flow<SummaryEntity?>

    @Query("SELECT * FROM SUMMARY WHERE call_id = :callId LIMIT 1")
    suspend fun findByCallId(callId: Long): SummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SummaryEntity): Long

    @Query("DELETE FROM SUMMARY WHERE call_id = :callId")
    suspend fun deleteByCallId(callId: Long)
}
