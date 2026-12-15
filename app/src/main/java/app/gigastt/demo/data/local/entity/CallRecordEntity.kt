package app.gigastt.demo.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * `CALL_RECORD` — зарегистрированный аудиофайл звонка.
 *
 * Имена столбцов и таблиц один в один с ER-диаграммой (`structure/database/er-diagram.md`).
 */
@Entity(tableName = "CALL_RECORD")
data class CallRecordEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "title")
    val title: String,
    /** UNIQUE: один и тот же SAF-document регистрируется один раз. */
    @ColumnInfo(name = "file_uri")
    val fileUri: String,
    @ColumnInfo(name = "duration")
    val duration: Long = 0,
    @ColumnInfo(name = "datetime")
    val dateTime: Long,
    @ColumnInfo(name = "is_favourite")
    val isFavourite: Boolean = false,
    /** Статус конвейера: см. [app.gigastt.demo.domain.model.Recording.RecordingStatus]. */
    @ColumnInfo(name = "status")
    val status: String,
    /** Размер файла в байтах; в диаграмме не было, но нужен без чтения SAF. */
    @ColumnInfo(name = "size_bytes", defaultValue = "0")
    val sizeBytes: Long = 0
)
