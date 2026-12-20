package app.gigastt.demo.data.scanner

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * Наблюдает за изменениями в дереве SAF через ContentObserver.
 * Эмитит сигнал при любом изменении содержимого выбранной папки.
 */
object FolderObserver {

    fun observe(context: Context, treeUri: Uri): Flow<Unit> = callbackFlow {
        val uri = childDocumentsUri(treeUri)
        if (uri == null) {
            close()
            return@callbackFlow
        }
        val resolver = context.contentResolver
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, changedUri: Uri?) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(uri, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.distinctUntilChanged().flowOn(Dispatchers.Main)

    private fun childDocumentsUri(treeUri: Uri): Uri? = runCatching {
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
    }.getOrNull()
}
