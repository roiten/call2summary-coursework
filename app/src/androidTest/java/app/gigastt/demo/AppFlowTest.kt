package app.gigastt.demo

import android.app.Application
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AppFlowTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val tree = DocumentsContract.buildTreeDocumentUri("app.gigastt.demo.test.documents", "calls")

    @Test fun readyModelsSkipDownloadButEveryNewSessionStillRequiresConsentAndFolder() = runBlocking {
        val created = mutableListOf<File>()
        val stores = mutableListOf<ViewModelStore>()
        try {
            ModelStore.dir(app).mkdirs()
            ModelStore.FILES.forEach { model ->
                val file = File(ModelStore.dir(app), model.localName)
                if (!file.exists()) { file.writeText("installation-check-fixture"); created += file }
            }
            withContext(Dispatchers.Main) {
                val store = ViewModelStore().also(stores::add)
                val model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[AppViewModel::class.java]
                assertEquals(AppScreen.Welcome, model.state.screen)
                withTimeout(5000) { while (!model.state.modelsReady) yield() }
                assertTrue(model.state.modelsReady)
                model.start()
                model.acceptConsent()
                assertEquals(AppScreen.Consent, model.state.screen)
                model.setConsent(true)
                model.acceptConsent()
                assertEquals(AppScreen.Folder, model.state.screen)
                model.continueFromFolder()
                assertEquals(AppScreen.Folder, model.state.screen)
                model.selectFolder(tree)
                withTimeout(5000) { while (model.state.loadingFiles) yield() }
                assertNull(model.state.error)
                assertEquals(listOf("new.m4a", "old.wav"), model.state.recordings.map { it.name })
                model.continueFromFolder()
                withTimeout(5000) { while (model.state.screen == AppScreen.Folder) yield() }
                assertEquals(AppScreen.Recordings, model.state.screen)
                assertFalse(model.state.downloading)
                val secondStore = ViewModelStore().also(stores::add)
                val second = ViewModelProvider(secondStore, ViewModelProvider.AndroidViewModelFactory(app))[AppViewModel::class.java]
                assertEquals(AppScreen.Welcome, second.state.screen)
                assertFalse(second.state.consent)
                assertNull(second.state.folderUri)
                withTimeout(5000) { while (!second.state.modelsReady) yield() }
                assertTrue(second.state.modelsReady)
            }
        } finally {
            withContext(Dispatchers.Main) { stores.forEach { it.clear() } }
            created.forEach { it.delete() }
        }
    }

    @Test fun inaccessibleFolderShowsErrorAndCannotAdvance() = runBlocking {
        val store = ViewModelStore()
        try {
            withContext(Dispatchers.Main) {
                val model = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[AppViewModel::class.java]
                model.start()
                model.setConsent(true)
                model.acceptConsent()
                model.selectFolder(DocumentsContract.buildTreeDocumentUri("app.gigastt.demo.test.documents", "missing"))
                withTimeout(5000) { while (model.state.loadingFiles) yield() }
                assertNotNull(model.state.error)
                model.continueFromFolder()
                assertEquals(AppScreen.Folder, model.state.screen)
            }
        } finally { withContext(Dispatchers.Main) { store.clear() } }
    }
}
