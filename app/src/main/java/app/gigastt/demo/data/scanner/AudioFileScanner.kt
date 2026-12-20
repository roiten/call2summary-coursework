package app.gigastt.demo.data.scanner

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class AudioFile(
    val uri: String,
    val name: String,
    val modifiedAt: Long
)

data class AudioFolder(
    val name: String,
    val files: List<AudioFile>
)

class AudioFileScanner(private val context: Context) {

    suspend fun scan(treeUri: Uri): AudioFolder {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)

        val folderName = resolver.query(
            rootUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null,
            null,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) {
                throw IOException("Папка недоступна.")
            }
            val name = cursor.getString(0)
            val mime = cursor.getString(1)
            if (mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                throw IOException("Выбранный элемент не является папкой.")
            }
            name.substringAfterLast('/').ifBlank { name }
        } ?: throw IOException("Не удалось открыть выбранную папку.")

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val files = ArrayList<AudioFile>()
        val cursor = resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            ),
            null,
            null,
            null
        ) ?: throw IOException("Не удалось прочитать содержимое папки. Проверьте доступ.")

        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modifiedCol = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (c.moveToNext()) {
                coroutineContext.ensureActive()
                val id = c.getString(idCol) ?: continue
                val name = c.getString(nameCol) ?: continue
                val mime = c.getString(mimeCol)
                val modified = if (c.isNull(modifiedCol)) 0L else c.getLong(modifiedCol)
                if (!isAudio(name, mime)) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString()
                files += AudioFile(uri = uri, name = name, modifiedAt = modified.coerceAtLeast(0L))
            }
        }
        return AudioFolder(
            name = folderName,
            files = files.sortedWith(compareByDescending<AudioFile> { it.modifiedAt }.thenBy { it.name })
        )
    }

    private fun isAudio(name: String, mime: String?): Boolean {
        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) return false
        if (mime != null && (mime.startsWith("audio/") || mime == "application/ogg" || mime == "video/webm")) {
            return true
        }
        val dot = name.lastIndexOf('.')
        val ext = if (dot < 0) "" else name.substring(dot + 1).lowercase(Locale.ROOT)
        return ext in EXTENSIONS
    }

    companion object {
        private val EXTENSIONS = setOf(
            "wav", "wave", "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "webm", "mka"
        )
    }
}
