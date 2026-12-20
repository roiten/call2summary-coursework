package app.gigastt.demo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.presentation.ListUiState
import app.gigastt.demo.ui.components.BodyMd
import app.gigastt.demo.ui.components.BodySm
import app.gigastt.demo.ui.components.EmptyState
import app.gigastt.demo.ui.components.ErrorCard
import app.gigastt.demo.ui.components.IconCircleButton
import app.gigastt.demo.ui.components.LoadingState
import app.gigastt.demo.ui.components.MainHeader
import app.gigastt.demo.ui.components.RecordingRow
import app.gigastt.demo.ui.components.RowDivider
import app.gigastt.demo.ui.components.WeekStrip
import app.gigastt.demo.ui.dayKey
import app.gigastt.demo.ui.dayStartOffset
import app.gigastt.demo.ui.recordsWord
import app.gigastt.demo.ui.theme.HarmonyContainerHigh
import app.gigastt.demo.ui.theme.HarmonyOnSurface
import app.gigastt.demo.ui.theme.HarmonyOnSurfaceVariant
import app.gigastt.demo.ui.theme.HarmonySurface

@Composable
fun RecordingsScreen(
    state: ListUiState,
    onRecordingClick: (Recording) -> Unit,
    onPickFolder: () -> Unit,
    onRefresh: () -> Unit
) {
    var calendarExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedDayKey by rememberSaveable { mutableStateOf<Int?>(null) }

    val days = rememberWeekDays()
    val daysWithRecordings = state.recordings.map { dayKey(it.date) }.toSet()
    val visible = if (selectedDayKey == null) {
        state.recordings
    } else {
        state.recordings.filter { dayKey(it.date) == selectedDayKey }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonySurface)
    ) {
        MainHeader(title = "Записи") {
            IconCircleButton(
                icon = Icons.Outlined.CalendarToday,
                contentDescription = "Календарь",
                onClick = { calendarExpanded = !calendarExpanded },
                container = if (calendarExpanded) HarmonyContainerHigh else androidx.compose.ui.graphics.Color.Transparent,
                tint = HarmonyOnSurface
            )
        }
        if (calendarExpanded) {
            WeekStrip(
                days = days,
                selectedDayKey = selectedDayKey,
                daysWithRecordings = daysWithRecordings,
                onSelect = { dayStart ->
                    val key = dayKey(dayStart)
                    selectedDayKey = if (selectedDayKey == key) null else key
                }
            )
        }

        when {
            !state.initialized || (state.folderLoading && state.recordings.isEmpty()) -> {
                LoadingState(
                    message = if (!state.initialized) "Загрузка данных…" else "Сканируем папку…",
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp)
                )
            }
            state.error != null && state.recordings.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ErrorCard(
                        title = "Не удалось загрузить записи",
                        message = state.error,
                        onRetry = onRefresh
                    )
                    EmptyState(
                        title = "Проверьте папку с записями",
                        message = state.folderError
                            ?: "Выберите папку, в которую телефон сохраняет записи разговоров.",
                        actionLabel = "Сменить папку",
                        onAction = onPickFolder
                    )
                }
            }
            state.recordings.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        title = "Записей пока нет",
                        message = "В папке ${state.folderName.ifBlank { "Recordings/Call" }} нет аудиофайлов. Проверьте, что запись звонков на вашем устройстве включена.",
                        actionLabel = "Сменить папку",
                        onAction = onPickFolder
                    )
                }
            }
            visible.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        title = "В этот день записей нет",
                        message = "Выберите другой день в календаре или покажите все записи.",
                        actionLabel = "Показать все",
                        onAction = { selectedDayKey = null }
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    if (state.error != null) {
                        item(key = "error") {
                            ErrorCard(
                                title = "Не удалось обновить папку",
                                message = state.error,
                                onRetry = onRefresh,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (state.folderLoading) {
                        item(key = "loading") {
                            LoadingState(
                                message = "Сканируем папку…",
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                    if (selectedDayKey != null) {
                        item(key = "filter") {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(
                                    text = "Показаны записи за выбранный день · ${visible.size} ${recordsWord(visible.size)}",
                                    style = BodySm,
                                    color = HarmonyOnSurfaceVariant
                                )
                            }
                        }
                    }
                    items(visible, key = { it.id }) { recording ->
                        RecordingRow(
                            recording = recording,
                            progress = state.progress[recording.id],
                            onClick = { onRecordingClick(recording) }
                        )
                        RowDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun FavouritesScreen(
    state: ListUiState,
    onRecordingClick: (Recording) -> Unit,
    onRefresh: () -> Unit,
    onGoRecordings: () -> Unit,
    onPickFolder: () -> Unit
) {
    val favourites = state.favouriteRecordings
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonySurface)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonySurface)
    ) {
        MainHeader(title = "Избранное") {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(if (menuOpen) HarmonyContainerHigh else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center
            ) {
                app.gigastt.demo.ui.components.FourDotsIcon(color = HarmonyOnSurface)
            }
        }
        when {
            !state.initialized || (state.loading && state.recordings.isEmpty()) -> {
                LoadingState(
                    message = if (!state.initialized) "Загрузка данных…" else "Сканируем папку…",
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp)
                )
            }
            state.error != null && state.recordings.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ErrorCard(
                        title = "Не удалось загрузить записи",
                        message = state.error,
                        onRetry = onRefresh
                    )
                    EmptyState(
                        title = "Проверьте папку с записями",
                        message = state.folderError
                            ?: "Выберите папку, в которую телефон сохраняет записи разговоров.",
                        actionLabel = "Сменить папку",
                        onAction = onPickFolder
                    )
                }
            }
            favourites.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        title = "В избранном пока пусто",
                        message = "Нажмите на звёздочку в карточке записи, чтобы добавить её сюда.",
                        actionLabel = "К записям",
                        onAction = onGoRecordings
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    if (state.error != null) {
                        item(key = "error") {
                            ErrorCard(
                                title = "Не удалось обновить папку",
                                message = state.error,
                                onRetry = onRefresh,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    items(favourites, key = { it.id }) { recording ->
                        RecordingRow(
                            recording = recording,
                            progress = state.progress[recording.id],
                            onClick = { onRecordingClick(recording) }
                        )
                        RowDivider()
                    }
                }
            }
        }
    }
        if (menuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { menuOpen = false }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 58.dp, end = 8.dp)
                    .width(200.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(HarmonySurface)
                    .border(
                        1.dp,
                        app.gigastt.demo.ui.theme.HarmonyOutlineVariant,
                        androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    )
                    .padding(vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuOpen = false
                            onRefresh()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Text(text = "Обновить", style = BodyMd, color = HarmonyOnSurface)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuOpen = false
                            onPickFolder()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Text(text = "Выбрать папку", style = BodyMd, color = HarmonyOnSurface)
                }
            }
        }
    }
}

@Composable
private fun rememberWeekDays(): List<Long> =
    androidx.compose.runtime.remember {
        (6 downTo 0).map { offset -> dayStartOffset(-offset) }
    }


