package app.gigastt.demo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.presentation.ListUiState
import app.gigastt.demo.ui.EmptyState
import app.gigastt.demo.ui.HeroHeader
import app.gigastt.demo.ui.HeroIconButton
import app.gigastt.demo.ui.SectionLabel
import app.gigastt.demo.ui.SettingsRow
import app.gigastt.demo.ui.SettingsSwitch
import app.gigastt.demo.ui.TextAction
import app.gigastt.demo.ui.WeekStrip
import app.gigastt.demo.ui.dayKey
import app.gigastt.demo.ui.dayLabel
import app.gigastt.demo.ui.dayStartOffset
import app.gigastt.demo.ui.todayStart
import app.gigastt.demo.ui.RecordRow

/**
 * Список записей в стиле одобренного макета: градиентная шапка, полоска недели,
 * строки Telegram и плавающее меню (меню рисует вызывающий экран).
 *
 * Фильтр по дню наружу: экран показывает ровно тот список, который ему передали,
 * а выбранный день лишь подсвечивает полоска недели.
 */
@Composable
internal fun RecordingListScreen(
    state: ListUiState,
    onRefresh: () -> Unit,
    onOpen: (Recording) -> Unit,
    onPickFolder: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
    selectedDay: Long? = null,
    onSelectDay: (Long?) -> Unit = {},
    onToggleFavourite: (Recording) -> Unit = {},
    bottomPadding: Dp = 0.dp,
    emptyFiltered: Boolean = false,
    onClearFilter: () -> Unit = {},
    calendarInitiallyVisible: Boolean = false
) {
    RecordList(
        title = "Мои записи",
        subtitle = folderSubtitle(state),
        records = state.recordings,
        loading = state.loading,
        error = state.error,
        onRefresh = onRefresh,
        onPickFolder = onPickFolder,
        onOpen = onOpen,
        onToggleFavourite = onToggleFavourite,
        listState = listState,
        selectedDay = selectedDay,
        onSelectDay = onSelectDay,
        daysWithRecords = state.recordings,
        bottomPadding = bottomPadding,
        calendarInitiallyVisible = calendarInitiallyVisible,
        listTag = "recordings-list",
        emptyTitle = if (emptyFiltered) "В этот день записей нет" else "Пока нет записей",
        emptyText = if (emptyFiltered) {
            "Выберите другой день в календаре или покажите все записи."
        } else {
            "В выбранной папке нет аудиофайлов. Проверьте, что запись звонков включена, и обновите список."
        },
        emptyActionText = if (emptyFiltered) "Показать все записи" else "Обновить список",
        onEmptyAction = if (emptyFiltered) onClearFilter else onRefresh
    )
}

/** Избранное: те же строки, но только отмеченные звёздочкой. */
@Composable
internal fun FavouritesScreen(
    state: ListUiState,
    onOpen: (Recording) -> Unit,
    onToggleFavourite: (Recording) -> Unit,
    onRefresh: () -> Unit,
    onOpenRecordings: () -> Unit,
    bottomPadding: Dp = 0.dp
) {
    val favourites = remember(state.recordings) { state.recordings.filter { it.isFavourite } }
    RecordList(
        title = "Избранное",
        subtitle = if (favourites.isEmpty()) {
            "Отмеченные записи будут здесь"
        } else {
            "${favourites.size} ${recordsWord(favourites.size)}"
        },
        records = favourites,
        loading = state.loading,
        error = null,
        onRefresh = onRefresh,
        onPickFolder = onOpenRecordings,
        onOpen = onOpen,
        onToggleFavourite = onToggleFavourite,
        listState = rememberLazyListState(),
        selectedDay = null,
        onSelectDay = {},
        daysWithRecords = favourites,
        bottomPadding = bottomPadding,
        calendarInitiallyVisible = false,
        listTag = "favourites-list",
        emptyTitle = "В избранном пусто",
        emptyText = "Отмечайте записи звёздочкой в списке — они появятся здесь.",
        emptyActionText = "К записям",
        onEmptyAction = onOpenRecordings
    )
}

@Composable
private fun RecordList(
    title: String,
    subtitle: String?,
    records: List<Recording>,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onPickFolder: () -> Unit,
    onOpen: (Recording) -> Unit,
    onToggleFavourite: (Recording) -> Unit,
    listState: LazyListState,
    selectedDay: Long?,
    onSelectDay: (Long?) -> Unit,
    daysWithRecords: List<Recording>,
    bottomPadding: Dp,
    calendarInitiallyVisible: Boolean,
    listTag: String,
    emptyTitle: String,
    emptyText: String,
    emptyActionText: String,
    onEmptyAction: () -> Unit
) {
    var calendarVisible by rememberSaveable { mutableStateOf(calendarInitiallyVisible) }
    // Ключ дня в remember: после полуночи полоска пересобирается, а не остаётся вчерашней.
    val todayKey = dayKey(todayStart())
    val days = remember(todayKey) { (6 downTo 0).map { dayStartOffset(-it) } }
    val markedDays = remember(daysWithRecords) { daysWithRecords.map { it.date }.toSet() }

    Column(Modifier.fillMaxSize()) {
        HeroHeader(title = title, subtitle = subtitle) {
            HeroIconButton(Icons.Outlined.Refresh, "Обновить список", onClick = onRefresh)
            HeroIconButton(
                Icons.Outlined.DateRange,
                if (calendarVisible) "Скрыть календарь" else "Показать календарь"
            ) {
                calendarVisible = !calendarVisible
            }
        }
        if (calendarVisible) {
            WeekStrip(
                days = days,
                selectedDay = selectedDay,
                daysWithRecords = markedDays
            ) { day ->
                val sameDay = selectedDay != null && dayKey(selectedDay) == dayKey(day)
                onSelectDay(if (sameDay) null else day)
            }
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag(listTag),
            state = listState,
            contentPadding = PaddingValues(bottom = bottomPadding + 16.dp)
        ) {
            if (error != null) {
                item(key = "error") {
                    Column(Modifier.padding(16.dp)) {
                        ErrorCard(error)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = onRefresh) { Text("Повторить") }
                            TextButton(onClick = onPickFolder) { Text("Выбрать другую папку") }
                        }
                    }
                }
            } else if (records.isEmpty() && !loading) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Outlined.Folder,
                        title = emptyTitle,
                        text = emptyText
                    ) {
                        TextAction(emptyActionText, onEmptyAction)
                    }
                }
            } else {
                records.groupBy { dayKey(it.date) }.forEach { (key, dayRecords) ->
                    item(key = "day-$key") {
                        SectionLabel(dayLabel(dayRecords.first().date))
                    }
                    itemsIndexed(items = dayRecords, key = { _, item -> item.fileUri }) { index, recording ->
                        RecordRow(
                            recording = recording,
                            onClick = { onOpen(recording) },
                            onToggleFavourite = { onToggleFavourite(recording) }
                        )
                        if (index != dayRecords.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Заголовок-подпись под шапкой: папка и количество записей. */
private fun folderSubtitle(state: ListUiState): String {
    val folder = state.folderName.ifBlank { "Папка не выбрана" }
    val count = state.recordings.size
    return if (count == 0) folder else "$folder · $count ${recordsWord(count)}"
}

/** «1 запись», «2 записи», «5 записей». */
private fun recordsWord(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> "записей"
        mod10 == 1 -> "запись"
        mod10 in 2..4 -> "записи"
        else -> "записей"
    }
}

@Composable
internal fun ErrorCard(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Icon(
                Icons.Outlined.WarningAmber,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

private enum class SettingsDialog { About, Privacy }

/**
 * Настройки: папка, автообработка, состояние моделей и сведения о приложении.
 * Разделы сгруппированы так же, как в макете 4.1.
 */
@Composable
internal fun SettingsScreen(
    state: ListUiState,
    onPickFolder: () -> Unit,
    onRefresh: () -> Unit,
    onAutoTranscribe: (Boolean) -> Unit,
    onAutoSummary: (Boolean) -> Unit,
    bottomPadding: Dp = 0.dp
) {
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val context = LocalContext.current
    val version = remember(context) { appVersion(context) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HeroHeader(title = "Настройки")
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding)
        ) {
            Spacer(Modifier.height(4.dp))
            SettingsSection("Записи") {
                SettingsRow(
                    icon = null,
                    title = "Папка с записями",
                    subtitle = folderSubtitle(state),
                    showDivider = false,
                    onClick = onPickFolder,
                    trailing = { Chevron() }
                )
                SettingsRow(
                    icon = null,
                    title = "Авторасшифровка",
                    subtitle = "Начинать распознавание при открытии записи",
                    trailing = { SettingsSwitch(state.autoTranscribe, onAutoTranscribe) }
                )
                SettingsRow(
                    icon = null,
                    title = "Резюме после расшифровки",
                    subtitle = "Сразу составлять краткое содержание",
                    trailing = { SettingsSwitch(state.autoSummary, onAutoSummary) }
                )
            }

            SettingsSection("Обработка на устройстве") {
                SettingsRow(
                    icon = null,
                    title = "Распознавание речи",
                    subtitle = "GigaAM v3 · на устройстве",
                    showDivider = false,
                    trailing = { ModelState(state.modelsReady) }
                )
                SettingsRow(
                    icon = null,
                    title = "Резюме разговора",
                    subtitle = "Ruadapt Qwen3 4B · на устройстве",
                    trailing = { ModelState(state.llmReady) }
                )
                SettingsRow(
                    icon = null,
                    title = "Обновить список записей",
                    subtitle = "Перечитать выбранную папку",
                    onClick = onRefresh,
                    trailing = { Chevron() }
                )
            }

            SettingsSection("Приложение") {
                SettingsRow(
                    icon = null,
                    title = "О приложении",
                    subtitle = "Версия $version",
                    showDivider = false,
                    onClick = { dialog = SettingsDialog.About },
                    trailing = { Chevron() }
                )
                SettingsRow(
                    icon = null,
                    title = "Политика конфиденциальности",
                    onClick = { dialog = SettingsDialog.Privacy },
                    trailing = { Chevron() }
                )
            }

            Text(
                text = "Запись звонков выполняет системное приложение «Телефон». " +
                    "Обработка идёт на устройстве и работает без интернета.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.navigationBarsPadding())
        }
    }

    when (dialog) {
        SettingsDialog.About -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Call2Summary") },
            text = {
                Text(
                    "Версия $version (MVP)\n\n" +
                        "Расшифровка разговоров и резюме работают полностью на телефоне. " +
                        "Интернет нужен только для однократной загрузки моделей.\n\n" +
                        "Модели: GigaAM v3, WeSpeaker, Ruadapt Qwen3 4B (llama.cpp). " +
                        "Резюме не заменяет договор и не служит доказательством."
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("Понятно") }
            }
        )
        SettingsDialog.Privacy -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Конфиденциальность") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PrivacySection(
                        "Какие данные обрабатываются",
                        "Аудиофайлы записей из выбранной вами папки, а также созданные из них расшифровки и резюме."
                    )
                    PrivacySection(
                        "Где они хранятся",
                        "Только на телефоне, в закрытой папке приложения. Данные не передаются разработчику или третьим лицам."
                    )
                    PrivacySection(
                        "Передача в интернет",
                        "Записи, расшифровки и резюме не отправляются в сеть. Интернет используется только для однократной загрузки моделей."
                    )
                    PrivacySection(
                        "Удаление",
                        "Любую запись можно удалить вместе с расшифровкой и резюме — в меню записи."
                    )
                    PrivacySection(
                        "Законность записи",
                        "Законы о записи разговоров различаются. Ответственность за законность записи лежит на пользователе."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("Понятно") }
            }
        )
        null -> Unit
    }
}

@Composable
private fun PrivacySection(title: String, text: String) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    SectionLabel(title)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column { content() }
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.Filled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ModelState(ready: Boolean) {
    if (ready) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = "Готово",
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    } else {
        Text(
            "не загружена",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun appVersion(context: android.content.Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull().orEmpty().ifBlank { "0.1" }



