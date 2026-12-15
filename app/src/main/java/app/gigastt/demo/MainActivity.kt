package app.gigastt.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {

    /**
     * Последняя ошибка, поймавшаяся в необработанном исключении фонового потока.
     *
     * llama.cpp (`LlamaBridge`) грузит модель и считает токены на собственных `java.lang.Thread`,
     * а не в корутинах, поэтому любое исключение там — например `UnsatisfiedLinkError` при загрузке
     * `libllamajni.so` — не попадает в наш `try/catch` и убивает процесс. Ошибки из корутин ловятся
     * сами ([AppViewModel]); сюда доходит только то, что выброшено вне их, — показываем их
     * в интерфейсе вместо молчаливого закрытия приложения.
     */
    private var backgroundCrash by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installUncaughtExceptionGuard()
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
                    onCancelTranscription = model::cancelTranscription,
                    onGetSummary = model::requestSummary,
                    onBack = model::back,
                    crashMessage = backgroundCrash,
                    onDismissCrash = { backgroundCrash = null }
                )
            }
        }
    }

    private fun installUncaughtExceptionGuard() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val report = crashReport(error)
            // Handler уже вызван на главном потоке — прямое присваивание безопасно.
            val onMain = { backgroundCrash = report }
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                onMain()
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post(onMain)
            }
            // Не проглатываем исключение целиком: система/отладчик должны его увидеть,
            // но перед этим у пользователя будет шанс прочитать причину на экране.
            previous?.uncaughtException(thread, error)
        }
    }

    override fun onDestroy() {
        // Освобождаем память GPU/LLM, когда активити действительно умирает
        // (при смене конфигурации ViewModel и движок переживают пересоздание).
        if (isFinishing) LlmEngine.release()
        super.onDestroy()
    }
}

/**
 * Компактное описание падения: класс исключения, сообщение и первый кадр стека,
 * который относится к нашему коду или к MLC (это и указывает место отказа).
 */
internal fun crashReport(error: Throwable): String {
    val frame = generateSequence(error) { it.cause }
        .flatMap { it.stackTrace.asSequence() }
        .firstOrNull { it.isMeaningfulFrame() }
    val location = frame?.let { " в ${it.className.substringAfterLast('.')}.${it.methodName}()" }.orEmpty()
    val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
    return "${error.javaClass.simpleName}$location: $reason"
}

/** Кадр, который действительно указывает на место отказа, а не на обвязку. */
private fun StackTraceElement.isMeaningfulFrame(): Boolean {
    val name = className
    if (name.startsWith("java.") || name.startsWith("kotlin.") ||
        name.startsWith("kotlinx.") || name.startsWith("androidx.")
    ) return false
    if (name.endsWith("Test")) return false // стек самого теста, а не падение
    return name.startsWith("app.gigastt.")
}
