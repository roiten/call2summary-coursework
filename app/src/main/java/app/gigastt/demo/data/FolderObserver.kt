package app.gigastt.demo.data

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * Подписка на изменения в SAF-дереве пока приложение открыто.
 *
 * ContentResolver.registerContentObserver на URI childDocuments получает уведомления
 * от медиапровайдера и хранилищ, которые поддерживают notifyChange — то есть
 * большинство телефонных рекордеров и стандартный Files. Вызовы идут на Handler-потоке;
 * Flow эмитит Unit, когда система сообщила об изменении.
 */
object FolderObserver {

    /**
     * Возвращает Flow, который эмитит [Unit] каждый раз, когда в [treeUri] что-то изменилось.
     * [descendant] = true — наблюдать рекурсивно (нужно для подпапок).
     */
    fun observe(context: Context, treeUri: Uri): Flow<Unit> = callbackFlow {
        val childrenUri = childDocumentsUri(treeUri) ?: run {
            close(); return@callbackFlow
        }
        val resolver: ContentResolver = context.contentResolver
        val handler = Handler(Looper.getMainLooper())

        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // descendants = true: получаем уведомления и для вложенных папок, если они есть
        resolver.registerContentObserver(childrenUri, /* notifyForDescendants = */ true, observer)

        awaitClose { resolver.unregisterContentObserver(observer) }
    }.distinctUntilChanged().flowOn(Dispatchers.Main)

    private fun childDocumentsUri(treeUri: Uri): Uri? = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
    }.getOrNull()
}
