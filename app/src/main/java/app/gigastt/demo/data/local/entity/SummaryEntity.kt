package app.gigastt.demo.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * `SUMMARY` — краткое содержание записи, одно на запись (`call_id` UNIQUE).
 * Удаляется каскадом вместе с записью.
 */
@Entity(
    tableName = "SUMMARY",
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
data class SummaryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "call_id")
    val callId: Long,
    @ColumnInfo(name = "text")
    val text: String,
    @ColumnInfo(name = "created_at", defaultValue = "0")
    val createdAt: Long = 0
)
