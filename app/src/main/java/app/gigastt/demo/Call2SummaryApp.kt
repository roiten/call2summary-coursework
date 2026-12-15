package app.gigastt.demo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Transcription
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Call2SummaryApp(
    state: AppUiState,
    onStart: () -> Unit,
    onConsent: (Boolean) -> Unit,
    onAccept: () -> Unit,
    onPickFolder: () -> Unit,
    onContinue: () -> Unit,
    onDownload: () -> Unit,
    onRefresh: () -> Unit,
    onOpenRecording: (Recording) -> Unit,
    onRetryTranscription: () -> Unit,
    onCancelTranscription: () -> Unit,
    onGetSummary: () -> Unit,
    onBack: () -> Unit,
    crashMessage: String? = null,
    onDismissCrash: () -> Unit = {}
) {
    val listState = key(state.folderUri) { rememberLazyListState() }
    Box(Modifier.fillMaxSize()) {
        Surface(Modifier.fillMaxSize()) {
            when (state.screen) {
                AppScreen.Welcome -> WelcomeScreen(onStart)
                AppScreen.Consent -> ConsentScreen(state, onConsent, onAccept, onBack)
                AppScreen.Folder -> FolderScreen(state, onPickFolder, onContinue, onBack)
                AppScreen.Models -> ModelsScreen(state, onDownload, onBack)
                AppScreen.Recordings -> RecordingListScreen(state, onRefresh, onOpenRecording, onPickFolder, listState)
                AppScreen.Detail -> state.selectedRecording?.let { recording ->
                    key(recording.id) {
                        RecordingDetailScreen(
                            recording = recording,
                            transcription = state.transcription,
                            summary = state.summary,
                            summarizing = state.summarizing,
                            summaryProgress = state.summaryProgress,
                            transcriptionPercent = state.transcriptionPercent,
                            summaryError = state.summaryError,
                            onRetry = onRetryTranscription,
                            onCancel = onCancelTranscription,
                            onGetSummary = onGetSummary,
                            onBack = onBack
                        )
                    }
                }
            }
        }
        crashMessage?.let { CrashOverlay(it, onDismissCrash) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnboardingPage(
    step: String,
    title: String,
    onBack: (() -> Unit)? = null,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(step) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Назад")
                    } else Spacer(Modifier.width(40.dp))
                }
            )
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(title, style = MaterialTheme.typography.displaySmall)
            content()
        }
    }
}

@Composable
private fun ActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.heightIn(min = 56.dp), enabled = enabled, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun WelcomeScreen(onStart: () -> Unit) {
    OnboardingPage(
        step = "Call2Summary",
        title = "Резюме по вашим звонкам",
        footer = { ActionButton("Начать", onStart) }
    ) {
        BodyText("Расшифровка записанных разговоров — прямо на телефоне. Записи не покидают устройство.")
        Column {
            FeatureRow(Icons.Outlined.PhonelinkLock, "Всё остаётся на телефоне", "Работает без интернета")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FeatureRow(Icons.Outlined.RecordVoiceOver, "Кто что сказал", "Реплики разделены по собеседникам")
            FeatureRow(Icons.Outlined.GraphicEq, "Разговор под рукой", "Слушайте запись и перематывайте аудио")
        }
    }
}

@Composable
private fun ConsentScreen(state: AppUiState, onConsent: (Boolean) -> Unit, onAccept: () -> Unit, onBack: () -> Unit) {
    val steps = if (state.modelsReady) 2 else 3
    OnboardingPage(
        step = "Шаг 1 из $steps",
        title = "Прежде чем начать",
        onBack = onBack,
        footer = {
            Row(
                Modifier.fillMaxWidth().toggleable(state.consent, role = Role.Checkbox, onValueChange = onConsent)
                    .padding(vertical = 8.dp).testTag("consent"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(state.consent, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                Text("Я понимаю, что сам отвечаю за законность записи разговоров", style = MaterialTheme.typography.bodyMedium)
            }
            ActionButton("Продолжить", onAccept, enabled = state.consent)
        }
    ) {
        BodyText("Законы о записи разговоров различаются. За законность записи отвечаете вы — приложение только обрабатывает файлы, которые уже есть на телефоне.")
        Column {
            FeatureRow(Icons.Outlined.Lock, "Обработка только на устройстве", "Разработчик не получает доступа ни к записям, ни к результатам", false)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FeatureRow(Icons.Outlined.AutoAwesome, "ИИ может ошибаться", "Проверяйте важные детали по исходной аудиозаписи", false)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FeatureRow(Icons.Outlined.Handshake, "Не юридический документ", "Результат не служит доказательством и не даёт юридических оценок", false)
        }
    }
}

@Composable
private fun FolderScreen(state: AppUiState, onPick: () -> Unit, onContinue: () -> Unit, onBack: () -> Unit) {
    val selected = state.folderUri != null
    OnboardingPage(
        step = "Шаг 2 из ${if (state.modelsReady) 2 else 3}",
        title = "Где хранятся записи?",
        onBack = onBack,
        footer = {
            if (selected) {
                ActionButton("Далее", onContinue, Modifier.align(Alignment.CenterHorizontally), enabled = !state.loadingFiles && state.error == null)
                OutlinedButton(onPick, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 56.dp), enabled = !state.loadingFiles) {
                    Text("Выбрать другую папку")
                }
            } else {
                ActionButton("Выбрать папку с записями", onPick, Modifier.fillMaxWidth(), enabled = !state.loadingFiles)
            }
        }
    ) {
        if (selected) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column {
                    FeatureRow(Icons.Outlined.FolderOpen, state.folderName, "Выбранная папка")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    FeatureRow(Icons.Outlined.GraphicEq,
                        if (state.loadingFiles) "Читаем папку…" else "Записей найдено: ${state.recordings.size}",
                        "Только аудиофайлы в этой папке", false)
                }
            }
            Note("Обычно это Recordings/Call или MIUI/sound_recorder/call_rec. Если записей нет — включите запись звонков в приложении «Телефон».", Icons.AutoMirrored.Outlined.InsertDriveFile)
        } else {
            BodyText("Укажите папку, в которую приложение «Телефон» сохраняет записи разговоров. Выберите запись из списка, чтобы начать расшифровку.")
            Note("Приложение получит доступ только к выбранной папке — без разрешения «доступ ко всем файлам».", Icons.Outlined.Lock)
        }
        if (state.loadingFiles) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { ErrorNotice(it) }
    }
}

@Composable
private fun ModelsScreen(state: AppUiState, onDownload: () -> Unit, onBack: () -> Unit) {
    OnboardingPage(
        step = "Шаг 3 из 3",
        title = if (state.error == null) "Загрузка моделей" else "Не удалось загрузить модели",
        onBack = if (state.downloading) null else onBack,
        footer = {
            if (!state.downloading) ActionButton("Повторить загрузку", onDownload)
            else Text("Не закрывайте приложение до завершения загрузки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    ) {
        BodyText("Нужно один раз — около 1.8 ГБ (распознавание + Gemma). После загрузки приложение работает без интернета.")
        if (state.downloading) {
            Text(state.downloadProgress.ifBlank { "Подготавливаем загрузку…" }, style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth().testTag("model-progress"))
        }
        Column {
            FeatureRow(Icons.Outlined.GraphicEq, "Распознавание речи", "GigaAM v3 · на устройстве", false)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FeatureRow(Icons.Outlined.RecordVoiceOver, "Разделение по собеседникам", "WeSpeaker · диаризация", false)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FeatureRow(Icons.Outlined.AutoAwesome, "Резюме разговора", "Gemma 2 2B · llama.cpp · на устройстве", false)
        }
        state.error?.let { ErrorNotice(it) }
    }
}

/**
 * Показывает причину падения фонового потока поверх экрана.
 * Без него исключение в нативных потоках закрывает приложение молча
 * (и при следующем запуске виден стартовый экран — выглядит как «сброс» приложения).
 */
@Composable
private fun BoxScope.CrashOverlay(message: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize().testTag("crash-overlay"),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)
    ) {
        Surface(
            modifier = Modifier.align(Alignment.Center).padding(24.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Локальный движок остановился", style = MaterialTheme.typography.titleMedium)
                }
                SelectionContainer {
                    Text(
                        message,
                        Modifier.testTag("crash-message"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text("Понятно") }
                }
            }
        }
    }
}

@Composable
private fun BodyText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, subtitle: String, accent: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.padding(start = 20.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Note(text: String, icon: ImageVector) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorNotice(message: String) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
        Text(message, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

@Composable
internal fun RecordingListScreen(
    state: AppUiState,
    onRefresh: () -> Unit,
    onOpen: (Recording) -> Unit,
    onPickFolder: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("recordings-list"),
        state = listState
    ) {
        item(key = "header") {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(240.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.recordings_header),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop
                )

                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.5f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.5f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Мои записи",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 8.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = state.folderName,
                                modifier = Modifier.widthIn(max = 240.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(8.dp),
                    enabled = !state.loadingFiles
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Обновить список",
                        tint = Color.White
                    )
                }
            }
        }

        if (state.loadingFiles) {
            item(key = "loading") {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }

        if (state.error != null) {
            item(key = "error") {
                Column(Modifier.padding(16.dp)) {
                    ErrorNotice(state.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRefresh) {
                            Text("Повторить")
                        }
                        TextButton(onClick = onPickFolder) {
                            Text("Выбрать другую папку")
                        }
                    }
                }
            }
        }

        if (state.recordings.isEmpty() && !state.loadingFiles) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = "Пока нет записей",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(Modifier.height(12.dp))
                    BodyText(
                        "В выбранной папке нет аудиофайлов. Добавьте записи и обновите список."
                    )
                    TextButton(onClick = onRefresh) {
                        Text("Обновить список")
                    }
                }
            }
        } else {
            item(key = "list-top-spacing") {
                Spacer(Modifier.height(24.dp))
            }

            items(
                items = state.recordings,
                key = { it.fileUri }
            ) { recording ->
                Column(Modifier.padding(horizontal = 16.dp)) {
                    RecordingRow(
                        recording,
                        if (recording.id == state.selectedRecording?.id) state.transcription else Transcription.Absent
                    ) {
                        onOpen(recording)
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = 0.5f
                        )
                    )
                }
            }

            item(key = "list-bottom-spacing") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RecordingRow(recording: Recording, transcription: Transcription, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.size(72.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.GraphicEq, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column(Modifier.padding(start = 16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(recording.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(recordingDate(recording.dateTime), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val status = when {
                recording.status == Recording.RecordingStatus.Transcribing -> "Расшифровывается…"
                recording.status == Recording.RecordingStatus.Summarizing -> "Готовим резюме…"
                recording.status == Recording.RecordingStatus.Failed -> "Не удалось расшифровать"
                recording.status == Recording.RecordingStatus.Done -> "${formatPlaybackTime(recording.duration.toInt())} · Готово"
                transcription is Transcription.Ready -> "${formatPlaybackTime(transcription.durationMs.toInt())} · Расшифровано"
                else -> "${recordingSize(recording.sizeBytes)} · Аудиозапись"
            }
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = if (recording.status == Recording.RecordingStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (recording.status == Recording.RecordingStatus.Transcribing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecordingDetailScreen(
    recording: Recording,
    transcription: Transcription,
    summary: app.gigastt.demo.domain.model.Summary?,
    summarizing: Boolean,
    summaryProgress: String,
    transcriptionPercent: Int,
    summaryError: String?,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onGetSummary: () -> Unit,
    onBack: () -> Unit
) {
    val player = rememberRecordingPlayer(Uri.parse(recording.fileUri))
    val context = LocalContext.current
    // Кнопка активна только когда расшифровка готова и в ней есть речь.
    val transcriptReady = transcription is Transcription.Ready && transcription.segments.isNotEmpty()
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(recording.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(recordingDate(recording.dateTime), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Назад к записям") } }
            )
        },
        bottomBar = { RecordingPlayerBar(player) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("transcript-list"), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Саммари", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    FilledTonalButton(
                        onClick = onGetSummary,
                        enabled = transcriptReady && !summarizing,
                        modifier = Modifier.testTag("get-summary-button")
                    ) {
                        if (summarizing) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Готовим резюме…")
                        } else {
                            Text(if (summary != null && summary.text.isNotBlank()) "Обновить резюме" else "Получить резюме")
                        }
                    }
                }
            }
            item {
                when {
                    summaryError != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ErrorNotice(summaryError)
                        if (transcriptReady) TextButton(onClick = onGetSummary) { Text("Повторить") }
                    }
                    summarizing -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            // Для длинного разговора показываем номер фрагмента:
                            // иначе многоминутное ожидание выглядит как зависание.
                            summaryProgress.ifBlank { "Готовим резюме…" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("summary-progress")
                        )
                        if (transcriptReady) {
                            Text(
                                "Локальная модель на CPU: это может занять несколько минут.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    summary != null && summary.text.isNotBlank() -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    summary.text,
                                    Modifier.padding(16.dp).testTag("summary-text"),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Резюме", summary.text))
                                Toast.makeText(context, "Резюме скопировано", Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.Outlined.ContentCopy, "Копировать резюме") }
                        }
                    }
                    else -> Text(
                        if (transcriptReady) "Нажмите «Получить резюме», чтобы получить краткое содержание разговора."
                        else "Резюме станет доступно после расшифровки записи.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Расшифровка звонка", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    if (transcription is Transcription.Ready && transcription.segments.isNotEmpty()) {
                        IconButton(onClick = {
                            val text = transcription.segments.joinToString("\n\n") { segment ->
                                val label = segment.speakerNumber?.let { "Собеседник $it · " }.orEmpty()
                                "$label${formatPlaybackTime(segment.startMs.toInt())}\n${segment.text}"
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Расшифровка", text))
                            Toast.makeText(context, "Расшифровка скопирована", Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Outlined.ContentCopy, "Копировать расшифровку") }
                    }
                }
            }
            when (transcription) {
                Transcription.Processing -> item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Нативный движок не отдаёт прогресс, поэтому процент оценочный:
                        // ограничен 95%, а 100% появляется только по готовности.
                        val percent = transcriptionPercent.coerceIn(0, 100)
                        Text(
                            if (percent > 0) "Расшифровываем… $percent%" else "Создаём расшифровку…",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.testTag("transcription-progress")
                        )
                        if (percent in 1..99) {
                            LinearProgressIndicator(
                                progress = { percent / 100f },
                                modifier = Modifier.fillMaxWidth().testTag("transcription-progress-bar")
                            )
                        } else {
                            CircularProgressIndicator()
                        }
                        Text("Распознаём речь и разделяем собеседников. Это может занять несколько минут.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // Кнопка внизу экрана: пока идёт распознавание, это единственное
                        // действие, которое пользователю нужно, — прервать его.
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.fillMaxWidth().testTag("cancel-transcription-button")
                        ) {
                            Text("Отменить расшифровку")
                        }
                    }
                }
                Transcription.Absent -> item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Расшифровка не запущена.", style = MaterialTheme.typography.titleMedium)
                        Text("Запись ещё не распознавалась или распознавание было отменено.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ActionButton("Начать расшифровку", onRetry)
                    }
                }
                is Transcription.Failed -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ErrorNotice(transcription.message)
                        ActionButton("Повторить расшифровку", onRetry)
                    }
                }
                is Transcription.Ready -> {
                    if (transcription.segments.isEmpty()) item { BodyText("Речь не найдена. Попробуйте другую запись.") }
                    // Ключ — id сегмента в БД, но у ещё не сохранённых сегментов он 0
                    // у всех сразу, поэтому в ключ добавлена позиция.
                    itemsIndexed(transcription.segments, key = { index, segment ->
                        if (segment.id != 0L) segment.id else -(index.toLong() + 1)
                    }) { _, segment ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(segment.speakerNumber?.let { "Собеседник $it" } ?: "Речь", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                                TextButton(onClick = { player.seekTo(segment.startMs.toInt()) }, enabled = player.isReady) {
                                    Text(formatPlaybackTime(segment.startMs.toInt()))
                                }
                            }
                            SelectionContainer { Text(segment.text, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }
        }
    }
}

internal fun recordingDate(timestamp: Long): String =
    if (timestamp > 0) SimpleDateFormat("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru-RU")).format(Date(timestamp))
    else "Дата неизвестна"

private fun recordingSize(bytes: Long): String = when {
    bytes <= 0 -> "Размер неизвестен"
    bytes < 1024 * 1024 -> "${(bytes / 1024).coerceAtLeast(1)} КБ"
    else -> String.format(Locale.forLanguageTag("ru-RU"), "%.1f МБ", bytes / (1024.0 * 1024))
}
