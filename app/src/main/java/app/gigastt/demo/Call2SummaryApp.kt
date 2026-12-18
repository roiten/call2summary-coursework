package app.gigastt.demo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.gigastt.demo.presentation.AppViewModelFactory
import app.gigastt.demo.presentation.DetailViewModel
import app.gigastt.demo.presentation.ListUiState
import app.gigastt.demo.presentation.MainTab
import app.gigastt.demo.presentation.MainViewModel
import app.gigastt.demo.presentation.Screen
import app.gigastt.demo.ui.FloatingNav
import app.gigastt.demo.ui.HeroHeader
import app.gigastt.demo.ui.HintCard
import app.gigastt.demo.ui.PillButton
import app.gigastt.demo.ui.dayKey

/** Высота докнутого нижнего таб-бара — столько места список оставляет снизу. */
private val NavSpace = 72.dp

/** Корень интерфейса: экран выбирается по [Screen] из [MainViewModel]. */
@Composable
fun Call2SummaryApp(
    model: MainViewModel,
    onPickFolder: () -> Unit,
    crashMessage: String? = null,
    onDismissCrash: () -> Unit = {}
) {
    val state = model.state
    val recordingsListState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        Surface(Modifier.fillMaxSize()) {
            when (val screen = state.screen) {
                is Screen.Onboarding -> when (screen.step) {
                    Screen.Onboarding.Step.Welcome -> WelcomeScreen(model::start)
                    Screen.Onboarding.Step.Consent ->
                        ConsentScreen(state, model::setConsent, model::acceptConsent, model::back)
                    Screen.Onboarding.Step.Folder ->
                        FolderScreen(state, onPickFolder, model::continueFromFolder, model::back)
                    Screen.Onboarding.Step.Models -> ModelsScreen(state, model::downloadModels, model::back)
                }
                is Screen.Detail -> {
                    val recording = state.recordings.firstOrNull { it.id == screen.id }
                    key(screen.id) {
                        val detail: DetailViewModel = viewModel(
                            key = "detail-${screen.id}",
                            factory = AppViewModelFactory(LocalContext.current.applicationContext as App, screen.id)
                        )
                        val detailState by detail.state.collectAsStateWithLifecycle()
                        val streamingText by detail.streamingSummary.collectAsStateWithLifecycle()
                        RecordingDetailScreen(
                            state = detailState,
                            fallback = recording,
                            streamingText = streamingText,
                            onRetry = detail::transcribe,
                            onCancel = detail::cancel,
                            onGetSummary = detail::summarize,
                            onBack = model::back,
                            onToggleFavourite = { detailState.recording?.let(model::toggleFavourite) },
                            onDelete = { deleteFile ->
                                detailState.recording?.let { model.deleteRecording(it, deleteFile) }
                            }
                        )
                    }
                }
                else -> {
                    var selectedDay by rememberSaveable(state.folderUri?.toString()) {
                        mutableStateOf<Long?>(null)
                    }
                    val day = selectedDay
                    val visible = if (day == null) {
                        state.recordings
                    } else {
                        state.recordings.filter { dayKey(it.date) == dayKey(day) }
                    }
                    Box(Modifier.fillMaxSize()) {
                        when (screen) {
                            Screen.Favourites -> FavouritesScreen(
                                state = state,
                                onOpen = model::openRecording,
                                onToggleFavourite = model::toggleFavourite,
                                onRefresh = model::refreshRecordings,
                                onOpenRecordings = { model.selectTab(MainTab.Recordings) },
                                bottomPadding = NavSpace
                            )
                            Screen.Settings -> SettingsScreen(
                                state = state,
                                onPickFolder = onPickFolder,
                                onRefresh = model::refreshRecordings,
                                onAutoTranscribe = model::setAutoTranscribe,
                                onAutoSummary = model::setAutoSummary,
                                bottomPadding = NavSpace
                            )
                            else -> RecordingListScreen(
                                state = state.copy(recordings = visible),
                                onRefresh = model::refreshRecordings,
                                onOpen = model::openRecording,
                                onPickFolder = onPickFolder,
                                listState = recordingsListState,
                                selectedDay = selectedDay,
                                onSelectDay = { selectedDay = it },
                                onToggleFavourite = model::toggleFavourite,
                                bottomPadding = NavSpace,
                                emptyFiltered = day != null && visible.isEmpty() && state.recordings.isNotEmpty(),
                                onClearFilter = { selectedDay = null }
                            )
                        }
                        FloatingNav(
                            selected = when (screen) {
                                Screen.Favourites -> MainTab.Favourites
                                Screen.Settings -> MainTab.Settings
                                else -> MainTab.Recordings
                            },
                            onSelect = model::selectTab,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
        crashMessage?.let { CrashOverlay(it, onDismissCrash) }
    }
}
/**
 * Общий каркас онбординга: градиентная шапка с номером шага, прокручиваемое
 * содержимое и закреплённые кнопки внизу — как в макетах 1.1–1.7.
 */
@Composable
private fun OnboardingScaffold(
    step: String,
    onBack: (() -> Unit)? = null,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = step,
                    modifier = Modifier.padding(end = 12.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = step,
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = footer
        )
    }
}

@Composable
private fun PageTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Normal
    )
}

@Composable
private fun PageSubtitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Пункт списка возможностей: иконка, заголовок и пояснение. */
@Composable
private fun FeatureRow(icon: ImageVector, title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.padding(start = 16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                subtitle,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Белая карточка-группа для пунктов возможностей. */
@Composable
private fun FeatureCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(content = content)
    }
}

@Composable
private fun WelcomeScreen(onStart: () -> Unit) {
    OnboardingScaffold(
        step = "Call2Summary",
        footer = { PillButton("Начать", onStart, Modifier.fillMaxWidth()) }
    ) {
        Text(
            text = "Резюме по вашим звонкам",
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Normal
        )
        FeatureCard {
            FeatureRow(Icons.Outlined.Lock, "Всё остаётся на телефоне", "Работает без интернета")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FeatureRow(Icons.Outlined.Mic, "Кто что сказал", "Реплики разделены по собеседникам")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FeatureRow(Icons.Outlined.Event, "Даты, суммы, адреса", "Детали разговора собраны в резюме")
        }
    }
}

@Composable
private fun ConsentScreen(
    state: ListUiState,
    onConsent: (Boolean) -> Unit,
    onAccept: () -> Unit,
    onBack: () -> Unit
) {
    val steps = if (state.modelsReady) 2 else 3
    OnboardingScaffold(
        step = "Шаг 1 из $steps",
        onBack = onBack,
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = state.consent,
                        role = Role.Checkbox,
                        onValueChange = onConsent
                    )
                    .padding(vertical = 4.dp)
                    .testTag("consent"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = state.consent, onCheckedChange = null)
                Text(
                    text = "Я понимаю, что сам отвечаю за законность записи разговоров",
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            PillButton(
                text = "Продолжить",
                onClick = onAccept,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.consent
            )
        }
    ) {
        PageTitle("Прежде чем начать")
        PageSubtitle(
            "Законы о записи разговоров различаются. За законность записи отвечаете вы, " +
                "а приложение только обрабатывает файлы, которые уже есть на телефоне."
        )
        FeatureCard {
            FeatureRow(
                Icons.Outlined.Lock,
                "Обработка только на устройстве",
                "Разработчик не получает доступа ни к записям, ни к результатам"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FeatureRow(
                Icons.Outlined.AutoAwesome,
                "Резюме составляет ИИ",
                "Оно может ошибаться — проверяйте важные детали по расшифровке"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FeatureRow(
                Icons.Outlined.Handshake,
                "Резюме — не договор",
                "Не служит доказательством и не даёт юридических оценок"
            )
        }
        state.error?.let { ErrorCard(it) }
    }
}

@Composable
private fun FolderScreen(
    state: ListUiState,
    onPick: () -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit
) {
    val steps = if (state.modelsReady) 2 else 3
    val selected = state.folderUri != null
    OnboardingScaffold(
        step = "Шаг 2 из $steps",
        onBack = onBack,
        footer = {
            if (selected) {
                PillButton(
                    text = "Далее",
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading && state.error == null
                )
                PillButton(
                    text = "Выбрать другую папку",
                    onClick = onPick,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    outlined = true
                )
            } else {
                PillButton(
                    text = "Выбрать папку с записями",
                    onClick = onPick,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading
                )
            }
        }
    ) {
        PageTitle("Где хранятся записи?")
        if (selected) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column {
                    FeatureRow(
                        Icons.Outlined.FolderOpen,
                        state.folderName.ifBlank { "Выбранная папка" },
                        if (state.loading) "Читаем папку…" else "Записей найдено: ${state.recordings.size}"
                    )
                }
            }
            HintCard(
                Icons.Outlined.FolderOpen,
                "Обычно это Recordings/Call или MIUI/sound_recorder/call_rec. " +
                    "Если записей нет — включите запись звонков в приложении «Телефон»."
            )
        } else {
            PageSubtitle(
                "Укажите папку, в которую приложение «Телефон» сохраняет записи разговоров. " +
                    "Новые файлы будут расшифровываться автоматически."
            )
            HintCard(
                Icons.Outlined.Lock,
                "Приложение получит доступ только к выбранной папке — " +
                    "без разрешения «доступ ко всем файлам»."
            )
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { ErrorCard(it) }
    }
}

@Composable
private fun ModelsScreen(state: ListUiState, onDownload: () -> Unit, onBack: () -> Unit) {
    OnboardingScaffold(
        step = "Шаг 3 из 3",
        onBack = if (state.downloading) null else onBack,
        footer = {
            if (!state.downloading) {
                PillButton("Повторить загрузку", onDownload, Modifier.fillMaxWidth())
            } else {
                Text(
                    "Не закрывайте приложение до завершения загрузки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    ) {
        PageTitle(if (state.error == null) "Загрузка моделей" else "Не удалось загрузить модели")
        PageSubtitle(
            "Нужно один раз — около 3 ГБ (распознавание + Ruadapt Qwen3 4B). " +
                "После загрузки приложение работает без интернета."
        )
        if (state.downloading) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = state.downloadProgress.ifBlank { "Подготавливаем загрузку…" },
                        style = MaterialTheme.typography.titleSmall
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .testTag("model-progress")
                    )
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column {
                FeatureRow(Icons.Outlined.GraphicEq, "Распознавание речи", "GigaAM v3 · на устройстве")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                FeatureRow(Icons.Outlined.RecordVoiceOver, "Разделение по собеседникам", "WeSpeaker · диаризация")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                FeatureRow(Icons.Outlined.AutoAwesome, "Резюме разговора", "Ruadapt Qwen3 4B · llama.cpp · на устройстве")
            }
        }
        state.error?.let { ErrorCard(it) }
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
        modifier = Modifier
            .fillMaxSize()
            .testTag("crash-overlay"),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.WarningAmber,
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



