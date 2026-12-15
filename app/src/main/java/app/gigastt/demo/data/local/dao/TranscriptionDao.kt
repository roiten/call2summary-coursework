package app.gigastt.demo.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.gigastt.demo.data.local.entity.SpeakerEntity
import app.gigastt.demo.data.local.entity.TranscriptionEntity
import app.gigastt.demo.data.local.entity.TranscriptionSegmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptionDao {

    @Query("SELECT * FROM TRANSCRIPTION WHERE call_id = :callId LIMIT 1")
    fun observeByCallId(callId: Long): Flow<TranscriptionEntity?>

    @Query("SELECT * FROM TRANSCRIPTION WHERE call_id = :callId LIMIT 1")
    suspend fun findByCallId(callId: Long): TranscriptionEntity?

    @Query("SELECT * FROM TRANSCRIPTION_SEGMENT WHERE transcription_id = :transcriptionId ORDER BY start_time ASC, id ASC")
    fun observeSegments(transcriptionId: Long): Flow<List<TranscriptionSegmentEntity>>

    @Query("SELECT * FROM TRANSCRIPTION_SEGMENT WHERE transcription_id = :transcriptionId ORDER BY start_time ASC, id ASC")
    suspend fun segments(transcriptionId: Long): List<TranscriptionSegmentEntity>

    @Query("SELECT * FROM SPEAKER WHERE call_id = :callId ORDER BY id ASC")
    fun observeSpeakers(callId: Long): Flow<List<SpeakerEntity>>

    @Query("SELECT * FROM SPEAKER WHERE call_id = :callId ORDER BY id ASC")
    suspend fun speakers(callId: Long): List<SpeakerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranscription(entity: TranscriptionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSpeakers(speakers: List<SpeakerEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSegments(segments: List<TranscriptionSegmentEntity>)

    @Query("DELETE FROM TRANSCRIPTION_SEGMENT WHERE transcription_id = :transcriptionId")
    suspend fun deleteSegments(transcriptionId: Long)

    @Query("DELETE FROM TRANSCRIPTION WHERE call_id = :callId")
    suspend fun deleteByCallId(callId: Long)
}
