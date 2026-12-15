package app.gigastt.demo.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * `TRANSCRIPTION` — шапка расшифровки: одна на запись (`call_id` UNIQUE).
 * Сегменты лежат в [TranscriptionSegmentEntity], чтобы их можно было
 * читать/писать по отдельности и связывать со спикерами.
 */
@Entity(
    tableName = "TRANSCRIPTION",
    foreignKeys = [
        ForeignKey(
            entity = CallRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["call_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["call_id"], unique = true)]
)
data class TranscriptionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "call_id")
    val callId: Long,
    /** Длительность распознанной речи, мс. */
    @ColumnInfo(name = "duration", defaultValue = "0")
    val duration: Long = 0,
    @ColumnInfo(name = "created_at", defaultValue = "0")
    val createdAt: Long = 0
)

/** `SPEAKER` — участник разговора в рамках одной записи. */
@Entity(
    tableName = "SPEAKER",
    foreignKeys = [
        ForeignKey(
            entity = CallRecordEntity::class,
            parentColumns = ["id"],
            childColumns = ["call_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["call_id", "speaker_code"], unique = true)]
)
data class SpeakerEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "call_id")
    val callId: Long,
    /** Стабильный код из диаризации, например `S1`. */
    @ColumnInfo(name = "speaker_code")
    val speakerCode: String,
    @ColumnInfo(name = "speaker_name")
    val speakerName: String? = null,
    @ColumnInfo(name = "phone_number")
    val phoneNumber: String? = null
)

/** `TRANSCRIPTION_SEGMENT` — одна реплика расшифровки. */
@Entity(
    tableName = "TRANSCRIPTION_SEGMENT",
    foreignKeys = [
        ForeignKey(
            entity = TranscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transcription_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SpeakerEntity::class,
            parentColumns = ["id"],
            childColumns = ["speaker_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("transcription_id"), Index("speaker_id")]
)
data class TranscriptionSegmentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "transcription_id")
    val transcriptionId: Long,
    /** `null`, если диаризация не определила говорящего. */
    @ColumnInfo(name = "speaker_id")
    val speakerId: Long? = null,
    @ColumnInfo(name = "start_time")
    val startTime: Long,
    @ColumnInfo(name = "end_time")
    val endTime: Long,
    @ColumnInfo(name = "text")
    val text: String
)
