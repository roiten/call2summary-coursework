package app.gigastt.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        setContent {
            Call2SummaryTheme {
                val model: AppViewModel = viewModel()
                val state = model.state
                val folderPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { uri -> uri?.let(model::selectFolder) }
                BackHandler(state.screen != AppScreen.Welcome && state.screen != AppScreen.Recordings) {
                    model.back()
                }
                Call2SummaryApp(
                    state = state,
                    onStart = model::start,
                    onConsent = model::setConsent,
                    onAccept = model::acceptConsent,
                    onPickFolder = { folderPicker.launch(state.folderUri) },
                    onContinue = model::continueFromFolder,
                    onDownload = model::downloadModels,
                    onRefresh = model::refreshRecordings,
                    onOpenRecording = model::openRecording,
                    onRetryTranscription = model::retryTranscription,
                    onBack = model::back
                )
            }
        }
    }
}
