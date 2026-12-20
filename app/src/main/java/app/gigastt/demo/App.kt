package app.gigastt.demo

import android.app.Application
import app.gigastt.demo.background.BackgroundScan
import app.gigastt.demo.background.ProgressNotifications
import app.gigastt.demo.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {

    lateinit var container: AppContainer
        private set

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ProgressNotifications.ensureChannel(this)
        appScope.launch {
            runCatching { container.recordings.resetProcessing() }
        }
        BackgroundScan.schedule(this)
    }
}
