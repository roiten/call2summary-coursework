package app.gigastt.demo.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Аудиофайл выбранной папки. */
data class AudioFile(val uri: String, val name: String, val modifiedAt: Long)

data class AudioFolder(val name: String, val files: List<AudioFile>)

/** Чтение папки с записями через Storage Access Framework. */
class AudioFileScanner(private val context: Context) {

    suspend fun scan(treeUri: Uri): AudioFolder {
        val resolver = context.contentResolver
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        val directoryUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
        val name = resolver.query(
            directoryUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { cursor ->
            if (!cursor.moveToFirst() || cursor.getString(1) != DocumentsContract.Document.MIME_TYPE_DIR) {
                throw IOException("Выбранная папка недоступна.")
            }
            cursor.getString(0) ?: documentId.substringAfterLast(':')
        } ?: throw IOException("Не удалось открыть выбранную папку.")

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val files: List<AudioFile> = resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            ),
            null, null, null
        )?.use { cursor ->
            buildList<AudioFile> {
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val id = cursor.getString(0) ?: continue
                    val fileName = cursor.getString(1) ?: "audio"
                    if (!isAudio(fileName, cursor.getString(2))) continue
                    val modified = if (cursor.isNull(3)) 0L else cursor.getLong(3).coerceAtLeast(0L)
                    add(
                        AudioFile(
                            DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString(),
                            fileName,
                            modified
                        )
                    )
                }
            }
        } ?: throw IOException("Не удалось прочитать список записей. Выберите папку заново.")

        return AudioFolder(name, files.sortedWith(compareByDescending<AudioFile> { it.modifiedAt }.thenBy { it.name }))
    }

    private fun isAudio(name: String, mimeType: String?): Boolean {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (mime == "vnd.android.document/directory") return false
        return mime?.startsWith("audio/") == true || mime == "application/ogg" || mime == "video/webm" ||
            name.substringAfterLast('.', "").lowercase(Locale.ROOT) in EXTENSIONS
    }

    private companion object {
        val EXTENSIONS = setOf("wav", "wave", "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "webm", "mka")
    }
}

