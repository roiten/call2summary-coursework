package app.gigastt.demo

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.Summary
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.presentation.DetailUiState
import app.gigastt.demo.ui.Chip
import app.gigastt.demo.ui.HeroHeader
import app.gigastt.demo.ui.HeroIconButton
import app.gigastt.demo.ui.PillButton
import app.gigastt.demo.ui.durationLabel

/**
 * Карточка записи: резюме сверху, расшифровка ниже, плеер внизу.
 *
 * Шапка с градиентом закреплена, поэтому название и действия остаются на виду,
 * а содержимое прокручивается под ней — как на экране 3.1 макета.
 */
@Composable
internal fun RecordingDetailScreen(
    state: DetailUiState,
    fallback: Recording?,
    streamingText: String = "",
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onGetSummary: () -> Unit,
    onBack: () -> Unit,
    onToggleFavourite: () -> Unit = {},
    onDelete: (Boolean) -> Unit = {}
) {
    val recording = state.recording ?: fallback ?: return
    val summary = state.summary
    val summarizing = state.summarizing
    val readySegments = state.segments
    val transcriptReady = readySegments.isNotEmpty()
    val summaryError = state.error.takeIf { transcriptReady }
    val player = rememberRecordingPlayer(Uri.parse(recording.fileUri))
    val context = LocalContext.current
    val durationMs = recording.duration.takeIf { it > 0 } ?: readySegments.lastOrNull()?.endMs ?: 0L
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteAudioFile by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        HeroHeader(
            title = recording.title,
            subtitle = subtitle(recording, durationMs),
            tint = true,
            onBack = onBack,
            backDescription = "Назад к записям"
        ) {
            HeroIconButton(
                icon = if (recording.isFavourite) Icons.Filled.Star else Icons.Outlined.Star,
                description = if (recording.isFavourite) "Убрать из избранного" else "В избранное",
                onClick = onToggleFavourite,
                tint = if (recording.isFavourite) HarmonyAmber else MaterialTheme.colorScheme.onSurface
            )
            Box {
                HeroIconButton(Icons.Filled.MoreVert, "Действия с записью") { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (summary != null && summary.text.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("Копировать резюме") },
                            onClick = {
                                menuOpen = false
                                copy(context, "Резюме", summary.text, "Резюме скопировано")
                            }
                        )
                    }
                    if (transcriptReady) {
                        DropdownMenuItem(
                            text = { Text(if (summary == null) "Составить резюме" else "Обновить резюме") },
                            onClick = {
                                menuOpen = false
                                onGetSummary()
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Удалить запись", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            deleteAudioFile = false
                            confirmDelete = true
                        }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("transcript-list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
        ) {
            item(key = "summary-card") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Саммари",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (summary != null && summary.text.isNotBlank()) {
                                Chip("Создано ИИ", tonal = true)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SummaryBlock(
                            summary = summary,
                            summarizing = summarizing,
                            streamingText = streamingText,
                            summaryError = summaryError,
                            transcriptReady = transcriptReady,
                            onGetSummary = onGetSummary,
                            onCancelSummary = onCancel
                        )
                    }
                }
            }

            item(key = "transcript-card") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(Modifier.padding(vertical = 16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Расшифровка",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (transcriptReady) {
                                IconButton(onClick = {
                                    val text = readySegments.joinToString("\n\n") { segment ->
                                        val label = segment.speaker.takeIf { it > 0 }?.let { "Собеседник $it · " }.orEmpty()
                                        "$label${formatPlaybackTime(segment.startMs.toInt())}\n${segment.text}"
                                    }
                                    copy(context, "Расшифровка", text, "Расшифровка скопирована")
                                }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Копировать расшифровку")
                                }
                            }
                        }
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            when {
                                state.transcribing -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Создаём расшифровку…",
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.testTag("transcription-progress")
                                        )
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("transcription-progress-bar")
                                        )
                                        Text(
                                            text = "Распознаём речь и разделяем собеседников. Это может занять несколько минут.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(
                                            onClick = onCancel,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("cancel-transcription-button")
                                        ) { Text("Отменить расшифровку") }
                                    }
                                }

                                !transcriptReady && state.error != null -> {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        ErrorCard(state.error)
                                        PillButton("Повторить расшифровку", onRetry)
                                    }
                                }

                                !transcriptReady && recording.status == Recording.Status.DONE -> {
                                    Text(
                                        "Речь не найдена. Попробуйте другую запись.",
                                        modifier = Modifier.padding(vertical = 12.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                !transcriptReady -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("Расшифровка не запущена.", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Запись ещё не распознавалась или распознавание было отменено.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        PillButton("Начать расшифровку", onRetry)
                                    }
                                }

                                else -> readySegments.forEach { segment ->
                                    TranscriptTurn(
                                        segment = segment,
                                        canSeek = player.isReady,
                                        onSeek = { player.seekTo(segment.startMs.toInt()) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        RecordingPlayerBar(player)
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = {
                Icon(
                    Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Удалить запись?") },
            text = {
                Column {
                    Text(
                        "Расшифровка и резюме будут удалены с телефона. Это действие нельзя отменить.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = deleteAudioFile,
                                role = Role.Checkbox,
                                onValueChange = { deleteAudioFile = it }
                            )
                            .padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = deleteAudioFile, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Удалить и аудиофайл из папки записей",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(deleteAudioFile)
                }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun SummaryBlock(
    summary: Summary?,
    summarizing: Boolean,
    streamingText: String,
    summaryError: String?,
    transcriptReady: Boolean,
    onGetSummary: () -> Unit,
    onCancelSummary: () -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            summaryError != null -> {
                ErrorCard(summaryError)
                if (transcriptReady) TextButton(onClick = onGetSummary) { Text("Повторить") }
            }

            summarizing -> {
                Text(
                    text = "Составляем резюме…",
                    modifier = Modifier.testTag("summary-progress"),
                    style = MaterialTheme.typography.titleSmall
                )
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("summary-progress-bar")
                )
                // Старый текст во время генерации не показываем:
                // пока идёт summarizing, summary содержит предыдущее резюме
                // этой же записи, и показывать его означает показывать
                // «устаревший» результат под спиннером — визуально сбивает с толку.
                if (streamingText.isNotBlank()) {
                    Text(
                        text = streamingText,
                        modifier = Modifier.testTag("summary-text"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "Локальная модель на CPU: это может занять несколько минут.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onCancelSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel-summary-button")
                ) { Text("Отменить") }
            }

            summary != null && summary.text.isNotBlank() -> {
                SelectionContainer {
                    Text(
                        text = summary.text,
                        modifier = Modifier.testTag("summary-text"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Проверяйте важные детали по расшифровке — ИИ может ошибаться.",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onGetSummary,
                        enabled = transcriptReady && !summarizing,
                        modifier = Modifier.testTag("get-summary-button")
                    ) { Text("Обновить") }
                    IconButton(onClick = {
                        copy(context, "Резюме", summary.text, "Резюме скопировано")
                    }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Копировать резюме")
                    }
                }
            }

            else -> {
                Text(
                    text = if (transcriptReady) {
                        "Резюме пока нет — составьте его по расшифровке разговора."
                    } else {
                        "Резюме станет доступно после расшифровки записи."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (transcriptReady) {
                    FilledTonalButton(
                        onClick = onGetSummary,
                        enabled = !summarizing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("get-summary-button")
                    ) { Text("Получить резюме") }
                }
            }
        }
    }
}

@Composable
private fun TranscriptTurn(
    segment: TranscriptSegment,
    canSeek: Boolean,
    onSeek: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = segment.speaker.takeIf { it > 0 }?.let { "Собеседник $it" } ?: "Речь",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatPlaybackTime(segment.startMs.toInt()),
                modifier = Modifier
                    .clickable(enabled = canSeek, onClick = onSeek)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (canSeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        }
        SelectionContainer {
            Text(
                text = segment.text,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** Дата и время записи для подзаголовка шапки: «9 нояб. 2026, 08:47». */
internal fun recordingDate(timestamp: Long): String =
    if (timestamp > 0) {
        java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.forLanguageTag("ru-RU"))
            .format(java.util.Date(timestamp))
    } else {
        "Дата неизвестна"
    }

/** Дата и длительность для подзаголовка шапки. */
private fun subtitle(recording: Recording, durationMs: Long): String {
    val date = recordingDate(recording.date)
    val duration = durationLabel(durationMs)
    return if (duration.isBlank()) date else "$date · $duration"
}

private fun copy(context: Context, label: String, text: String, toast: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}




