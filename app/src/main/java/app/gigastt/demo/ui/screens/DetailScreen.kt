package app.gigastt.demo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gigastt.demo.RecordingPlayer
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.model.TranscriptSegment
import app.gigastt.demo.presentation.DetailUiState
import app.gigastt.demo.ui.clockLabel
import app.gigastt.demo.ui.components.AudioPlayerBar
import app.gigastt.demo.ui.components.BodyLg
import app.gigastt.demo.ui.components.BodyMd
import app.gigastt.demo.ui.components.BodySm
import app.gigastt.demo.ui.components.BottomSheetDialog
import app.gigastt.demo.ui.components.ErrorCard
import app.gigastt.demo.ui.components.FourDotsButton
import app.gigastt.demo.ui.components.HarmonyCard
import app.gigastt.demo.ui.components.HarmonyCheckbox
import app.gigastt.demo.ui.components.HarmonyDialog
import app.gigastt.demo.ui.components.HarmonyProgressBar
import app.gigastt.demo.ui.components.HarmonyTextField
import app.gigastt.demo.ui.components.IconCircleButton
import app.gigastt.demo.ui.components.LabelLg
import app.gigastt.demo.ui.components.LabelSm
import app.gigastt.demo.ui.components.LoadingState
import app.gigastt.demo.ui.components.MonoSm
import app.gigastt.demo.ui.components.PlayerFooter
import app.gigastt.demo.ui.components.PrimaryButton
import app.gigastt.demo.ui.components.SpeakerChip
import app.gigastt.demo.ui.components.StatusBadge
import app.gigastt.demo.ui.components.SubscreenHeader
import app.gigastt.demo.ui.components.TextAction
import app.gigastt.demo.ui.components.TitleLg
import app.gigastt.demo.ui.components.TitleMd
import app.gigastt.demo.ui.durationLabel
import app.gigastt.demo.ui.recordingDate
import app.gigastt.demo.ui.speakerTitle
import app.gigastt.demo.ui.theme.HarmonyAmber
import app.gigastt.demo.ui.theme.HarmonyBlue
import app.gigastt.demo.ui.theme.HarmonyCanvas
import app.gigastt.demo.ui.theme.HarmonyContainer
import app.gigastt.demo.ui.theme.HarmonyContainerHigh
import app.gigastt.demo.ui.theme.HarmonyError
import app.gigastt.demo.ui.theme.HarmonyInk
import app.gigastt.demo.ui.theme.HarmonyOnSurface
import app.gigastt.demo.ui.theme.HarmonyOnSurfaceVariant
import app.gigastt.demo.ui.theme.HarmonyOutlineVariant
import app.gigastt.demo.ui.theme.HarmonyPrimaryContainer
import app.gigastt.demo.ui.theme.HarmonySurface
import app.gigastt.demo.ui.theme.HarmonySurfaceLow
import app.gigastt.demo.ui.theme.White

private data class SummaryLine(
    val text: String,
    val timestampMs: Long?
)

private data class SummarySection(
    val title: String,
    val lines: List<SummaryLine>
)

private data class FragmentTarget(
    val title: String,
    val timestampMs: Long,
    val segmentStartMs: Long?
)

@Composable
fun DetailScreen(
    state: DetailUiState,
    streamingSummary: String,
    onBack: () -> Unit,
    onTranscribe: () -> Unit,
    onSummarize: () -> Unit,
    onCancel: () -> Unit,
    onToggleFavourite: () -> Unit,
    onDeleteSummary: () -> Unit,
    onDeleteProcessing: () -> Unit,
    onSaveSpeakerNames: (Map<Int, String>) -> Unit,
    onDeleteConfirmed: (Boolean) -> Unit,
    onClearError: () -> Unit
) {
    val context = LocalContext.current
    val recording = state.recording
    val speakers = remember(state.segments) {
        state.segments.map { if (it.speaker <= 0) 1 else it.speaker }.distinct().sorted()
    }
    var menuOpen by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDeleteProcessingDialog by remember { mutableStateOf(false) }
    var showSpeakerDialog by remember { mutableStateOf(false) }
    var fragmentTarget by remember { mutableStateOf<FragmentTarget?>(null) }
    var speakerFilter by remember(recording?.id) { mutableStateOf<Int?>(null) }
    var activeJumpMs by remember(recording?.id) { mutableStateOf<Long?>(null) }
    var draftNames by remember(recording?.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }

    val player = remember(recording?.fileUri) {
        recording?.fileUri?.let { uri ->
            runCatching { RecordingPlayer(context, Uri.parse(uri)) }.getOrNull()
        }
    }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        if (recording == null) {
            SubscreenHeader(title = "Запись", onBack = onBack)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    state.loading -> LoadingState(message = "Загружаем запись…")
                    state.error != null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ErrorCard(
                            title = "Запись недоступна",
                            message = state.error,
                            onRetry = onBack,
                            retryLabel = "Назад"
                        )
                    }
                    else -> LoadingState(message = "Загружаем запись…")
                }
            }
            return@Column
        }

        val effectiveDuration = maxOf(
            recording.duration,
            state.segments.lastOrNull()?.endMs ?: 0L,
            (player?.durationMs ?: 0).toLong()
        )

        SubscreenHeader(
            title = recording.title.ifBlank { "Запись" },
            subtitle = "${recordingDate(recording.date)} · ${durationLabel(effectiveDuration)}",
            onBack = onBack,
            actions = {
                IconCircleButton(
                    icon = if (recording.isFavourite) Icons.Filled.Star else Icons.Outlined.Star,
                    contentDescription = if (recording.isFavourite) "Убрать из избранного" else "Добавить в избранное",
                    onClick = onToggleFavourite,
                    tint = if (recording.isFavourite) HarmonyAmber else HarmonyOnSurface
                )
                FourDotsButton(
                    onClick = { menuOpen = true },
                    container = if (menuOpen) HarmonyContainerHigh else Color.Transparent
                )
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.error != null) {
                    item(key = "error") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ErrorCard(
                                title = "Не удалось выполнить обработку",
                                message = state.error
                            )
                            TextAction(
                                text = "Скрыть",
                                onClick = onClearError,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }

                // ---- Блок саммари / статуса обработки ----
                item(key = "summary") {
                    when {
                        state.summarizing -> SummaryInProgressCard(
                            percent = state.progress,
                            streaming = streamingSummary,
                            onCancel = onCancel
                        )
                        state.transcribing -> ProcessingCard(
                            title = "Расшифровка",
                            message = "Распознаём речь на устройстве…",
                            percent = state.progress,
                            note = "Идёт локальная расшифровка с разделением по собеседникам.",
                            onCancel = onCancel
                        )
                        state.hasSummary -> SummaryCard(
                            summaryText = state.summary.text,
                            onJump = { line ->
                                val segment = nearestSegment(state.segments, line.timestampMs)
                                val targetMs = line.timestampMs ?: segment?.startMs ?: 0L
                                activeJumpMs = segment?.startMs ?: targetMs
                                player?.seekTo((segment?.startMs ?: targetMs).toInt())
                                fragmentTarget = FragmentTarget(
                                    title = line.text.take(48).ifBlank { "Фрагмент" },
                                    timestampMs = targetMs,
                                    segmentStartMs = segment?.startMs
                                )
                            }
                        )
                        recording.status == RecordingStatus.NEW -> ReadyCard(
                            title = "Запись ещё не обработана",
                            badge = "Ожидает",
                            message = "Расшифруем речь локально на телефоне и разделим реплики по собеседникам. Это можно сделать офлайн.",
                            buttonText = "Расшифровать",
                            onButton = onTranscribe
                        )
                        recording.status == RecordingStatus.FAILED -> ReadyCard(
                            title = "Не удалось обработать запись",
                            badge = "Ошибка",
                            message = "Проверьте, что файл не повреждён и модели загружены, затем повторите попытку.",
                            buttonText = "Повторить расшифровку",
                            onButton = onTranscribe
                        )
                        recording.status == RecordingStatus.PROCESSING -> ProcessingCard(
                            title = "Обработка",
                            message = "Запись обрабатывается в фоне…",
                            percent = state.progress,
                            note = "Можно свернуть приложение — прогресс сохранится.",
                            onCancel = onCancel
                        )
                        state.hasTranscript -> SummaryNotReadyCard(onSummarize = onSummarize)
                        else -> ReadyCard(
                            title = "Запись ещё не обработана",
                            badge = "Ожидает",
                            message = "Нажмите кнопку ниже, чтобы расшифровать запись на устройстве.",
                            buttonText = "Расшифровать",
                            onButton = onTranscribe
                        )
                    }
                }

                // ---- Блок расшифровки ----
                if (state.hasTranscript) {
                    item(key = "transcript-header") {
                        TranscriptHeaderCard(
                            speakers = speakers,
                            speakerNames = state.speakerNames,
                            selectedSpeaker = speakerFilter,
                            onSelectSpeaker = { speakerFilter = it }
                        )
                    }
                    val visibleSegments = if (speakerFilter == null) {
                        state.segments
                    } else {
                        state.segments.filter {
                            val normalized = if (it.speaker <= 0) 1 else it.speaker
                            normalized == speakerFilter
                        }
                    }
                    if (visibleSegments.isEmpty()) {
                        item(key = "transcript-empty-filter") {
                            HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "У выбранного собеседника нет реплик.",
                                    style = BodyMd,
                                    color = HarmonyOnSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = visibleSegments,
                            key = { "${it.startMs}-${it.endMs}-${it.speaker}-${it.text.hashCode()}" }
                        ) { segment ->
                            TranscriptTurnRow(
                                segment = segment,
                                speakerName = speakerTitle(segment.speaker, state.speakerNames),
                                highlighted = activeJumpMs != null &&
                                    kotlin.math.abs(segment.startMs - activeJumpMs!!) <= 600L,
                                onClick = {
                                    activeJumpMs = segment.startMs
                                    player?.seekTo(segment.startMs.toInt())
                                }
                            )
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
                        .padding(top = 8.dp, end = 8.dp)
                        .width(220.dp)
                        .shadow(8.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(HarmonySurface)
                        .border(1.dp, HarmonyOutlineVariant, RoundedCornerShape(12.dp))
                        .padding(vertical = 4.dp)
                ) {
                    MenuRow(text = "Переименовать собеседников") {
                        menuOpen = false
                        draftNames = buildSpeakerDraft(speakers, state.speakerNames)
                        showSpeakerDialog = true
                    }
                    MenuRow(
                        text = "Расшифровать заново",
                        enabled = !state.busy
                    ) {
                        menuOpen = false
                        onTranscribe()
                    }
                    MenuRow(
                        text = "Составить резюме заново",
                        enabled = !state.busy && state.hasTranscript
                    ) {
                        menuOpen = false
                        onSummarize()
                    }
                    MenuRow(
                        text = "Удалить саммари",
                        enabled = state.hasSummary
                    ) {
                        menuOpen = false
                        onDeleteSummary()
                    }
                    MenuRow(
                        text = "Скопировать саммари",
                        enabled = state.hasSummary
                    ) {
                        menuOpen = false
                        copyToClipboard(context, "Саммари", state.summary.text)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .height(1.dp)
                            .background(HarmonyOutlineVariant)
                    )
                    MenuRow(
                        text = "Удалить обработку",
                        enabled = state.hasTranscript || state.hasSummary || state.busy,
                        destructive = true
                    ) {
                        menuOpen = false
                        showDeleteProcessingDialog = true
                    }
                    MenuRow(
                        text = "Удалить запись",
                        destructive = true
                    ) {
                        menuOpen = false
                        showDeleteDialog = true
                    }
                }
            }
        }

        if (player != null) {
            PlayerFooter(player = player, fallbackDurationMs = effectiveDuration)
        }
    }

    fragmentTarget?.let { target ->
        FragmentSheet(
            target = target,
            segments = state.segments,
            speakerNames = state.speakerNames,
            player = player,
            durationMs = maxOf(recording?.duration ?: 0L, state.segments.lastOrNull()?.endMs ?: 0L),
            onDismiss = { fragmentTarget = null },
            onSeek = { segment ->
                activeJumpMs = segment.startMs
                player?.seekTo(segment.startMs.toInt())
            }
        )
    }

    if (showDeleteProcessingDialog) {
        HarmonyDialog(
            onDismiss = { showDeleteProcessingDialog = false },
            title = "Удалить обработку?",
            message = "Расшифровка и резюме будут удалены с телефона. Запись и аудиофайл останутся.",
            confirmText = "Удалить",
            destructive = true,
            onConfirm = {
                showDeleteProcessingDialog = false
                onDeleteProcessing()
            }
        )
    }

    if (showDeleteDialog) {
        var deleteAudio by remember { mutableStateOf(false) }
        HarmonyDialog(
            onDismiss = { showDeleteDialog = false },
            title = "Удалить запись?",
            message = "Запись, расшифровка и резюме будут удалены с телефона. Это действие нельзя отменить.",
            confirmText = "Удалить",
            destructive = true,
            onConfirm = {
                showDeleteDialog = false
                onDeleteConfirmed(deleteAudio)
            },
            content = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { deleteAudio = !deleteAudio }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HarmonyCheckbox(
                        checked = deleteAudio,
                        onCheckedChange = { deleteAudio = it }
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Удалить и аудиофайл из папки записей",
                        style = BodyMd,
                        color = HarmonyOnSurface
                    )
                }
            }
        )
    }

    if (showSpeakerDialog) {
        HarmonyDialog(
            onDismiss = { showSpeakerDialog = false },
            title = "Собеседники",
            confirmText = "Сохранить",
            onConfirm = {
                showSpeakerDialog = false
                val cleaned = draftNames.mapValues { (_, value) -> value.trim() }
                onSaveSpeakerNames(cleaned)
            },
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    speakers.ifEmpty { listOf(1) }.forEach { speaker ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Собеседник $speaker",
                                style = LabelSm,
                                color = HarmonyOnSurfaceVariant
                            )
                            HarmonyTextField(
                                value = draftNames[speaker].orEmpty(),
                                onValueChange = { value ->
                                    draftNames = draftNames + (speaker to value)
                                },
                                placeholder = "Собеседник $speaker",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        )
    }
}

private fun buildSpeakerDraft(
    speakers: List<Int>,
    saved: Map<Int, String>
): Map<Int, String> {
    val ids = speakers.ifEmpty { listOf(1) }
    return ids.associateWith { speaker -> saved[speaker].orEmpty() }
}

@Composable
private fun MenuRow(
    text: String,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Text(
            text = text,
            style = BodyMd,
            color = when {
                !enabled -> HarmonyOnSurfaceVariant.copy(alpha = 0.4f)
                destructive -> HarmonyError
                else -> HarmonyOnSurface
            }
        )
    }
}

@Composable
private fun SummaryCard(
    summaryText: String,
    onJump: (SummaryLine) -> Unit
) {
    val sections = remember(summaryText) { parseSummary(summaryText) }
    HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Саммари", style = TitleLg, color = HarmonyOnSurface)
                StatusBadge(
                    text = "Создано ИИ",
                    background = HarmonyPrimaryContainer,
                    contentColor = HarmonyInk
                )
            }
            sections.forEachIndexed { sectionIndex, section ->
                if (sectionIndex > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(HarmonyOutlineVariant)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (section.title.isNotBlank()) {
                        Text(
                            text = section.title,
                            style = TitleMd,
                            color = HarmonyOnSurface
                        )
                    }
                    val isAgreement = section.title.contains("договор", ignoreCase = true) ||
                        section.title.contains("задач", ignoreCase = true)
                    val isParagraph = section.title.equals("Итог", ignoreCase = true) ||
                        (!isAgreement && section.lines.size == 1 && section.lines.first().timestampMs == null)
                    if (isParagraph) {
                        Text(
                            text = section.lines.joinToString(" ") { it.text },
                            style = BodyMd,
                            color = HarmonyOnSurfaceVariant
                        )
                    } else {
                        section.lines.forEach { line ->
                            if (isAgreement) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = line.text,
                                        style = BodyMd,
                                        color = HarmonyOnSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (line.timestampMs != null) {
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = clockLabel(line.timestampMs),
                                            style = BodySm,
                                            color = HarmonyBlue,
                                            textDecoration = TextDecoration.Underline,
                                            modifier = Modifier.clickable { onJump(line) }
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "•",
                                        style = BodyMd,
                                        color = HarmonyOnSurfaceVariant,
                                        modifier = Modifier.width(14.dp)
                                    )
                                    Text(
                                        text = line.text,
                                        style = BodyMd,
                                        color = HarmonyOnSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (line.timestampMs != null) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = clockLabel(line.timestampMs),
                                            style = BodySm,
                                            color = HarmonyBlue,
                                            textDecoration = TextDecoration.Underline,
                                            modifier = Modifier.clickable { onJump(line) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HarmonyOutlineVariant)
            )
            Text(
                text = "Резюме составлено ИИ на телефоне — нажимайте на таймкоды, чтобы проверить реплику.",
                style = BodySm,
                color = HarmonyOnSurfaceVariant
            )
        }
    }
}

@Composable
private fun SummaryInProgressCard(
    percent: Int?,
    streaming: String,
    onCancel: () -> Unit
) {
    HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Саммари", style = TitleLg, color = HarmonyOnSurface)
                StatusBadge(text = "Создаётся…")
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Составляем резюме…",
                        style = BodyMd,
                        color = HarmonyOnSurface
                    )
                    if (percent != null) {
                        Text(
                            text = "$percent%",
                            style = MonoSm,
                            color = HarmonyOnSurface
                        )
                    }
                }
                HarmonyProgressBar(progress = percent?.let { it / 100f })
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StepRow(label = "Загрузка модели", state = StepState.Done)
                StepRow(label = "Анализ разговора", state = StepState.InProgress)
                StepRow(
                    label = "Даты и ссылки на фрагменты",
                    state = if ((percent ?: 0) >= 85) StepState.Done else StepState.Next
                )
            }
            if (streaming.isNotBlank()) {
                Text(
                    text = streaming.trim(),
                    style = BodySm,
                    color = HarmonyOnSurfaceVariant,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(HarmonySurfaceLow)
                        .padding(10.dp)
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HarmonyOutlineVariant)
            )
            Text(
                text = "Обычно 1–2 минуты, без интернета. Можно свернуть приложение — резюме сохранится.",
                style = BodySm,
                color = HarmonyOnSurfaceVariant
            )
            TextAction(
                text = "Отменить",
                onClick = onCancel,
                color = HarmonyError,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

private enum class StepState { Done, InProgress, Next }

@Composable
private fun StepRow(label: String, state: StepState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = BodyMd,
            color = if (state == StepState.Next) HarmonyOnSurfaceVariant else HarmonyOnSurface
        )
        when (state) {
            StepState.Done -> Text(text = "Готово", style = LabelSm, color = HarmonyBlue)
            StepState.InProgress -> CircularProgressIndicator(
                color = HarmonyBlue,
                strokeWidth = 2.dp,
                trackColor = HarmonyContainerHigh,
                modifier = Modifier.size(16.dp)
            )
            StepState.Next -> Text(text = "Далее", style = LabelSm, color = HarmonyOnSurfaceVariant)
        }
    }
}

@Composable
private fun ProcessingCard(
    title: String,
    message: String,
    percent: Int?,
    note: String,
    onCancel: () -> Unit
) {
    HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = TitleLg, color = HarmonyOnSurface)
                StatusBadge(text = "Создаётся…")
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = message, style = BodyMd, color = HarmonyOnSurface)
                    if (percent != null) {
                        Text(text = "$percent%", style = MonoSm, color = HarmonyOnSurface)
                    }
                }
                HarmonyProgressBar(progress = percent?.let { it / 100f })
            }
            Text(text = note, style = BodySm, color = HarmonyOnSurfaceVariant)
            TextAction(
                text = "Отменить",
                onClick = onCancel,
                color = HarmonyError,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

@Composable
private fun ReadyCard(
    title: String,
    badge: String,
    message: String,
    buttonText: String,
    onButton: () -> Unit
) {
    HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = TitleLg,
                    color = HarmonyOnSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusBadge(text = badge)
            }
            Text(text = message, style = BodyMd, color = HarmonyOnSurfaceVariant)
            PrimaryButton(text = buttonText, onClick = onButton)
        }
    }
}

@Composable
private fun SummaryNotReadyCard(onSummarize: () -> Unit) {
    HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Саммари", style = TitleLg, color = HarmonyOnSurface)
                StatusBadge(text = "Не создано")
            }
            Text(
                text = "Расшифровка готова. Резюме можно составить локально на телефоне — без интернета.",
                style = BodyMd,
                color = HarmonyOnSurfaceVariant
            )
            PrimaryButton(text = "Получить резюме", onClick = onSummarize)
        }
    }
}

@Composable
private fun TranscriptHeaderCard(
    speakers: List<Int>,
    speakerNames: Map<Int, String>,
    selectedSpeaker: Int?,
    onSelectSpeaker: (Int?) -> Unit
) {
    HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Расшифровка", style = TitleLg, color = HarmonyOnSurface)
                Text(
                    text = "${speakers.size} ${pluralSpeakers(speakers.size)}",
                    style = BodySm,
                    color = HarmonyOnSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeakerChip(
                    label = "Все",
                    selected = selectedSpeaker == null,
                    onClick = { onSelectSpeaker(null) }
                )
                speakers.forEach { speaker ->
                    SpeakerChip(
                        label = speakerTitle(speaker, speakerNames),
                        selected = selectedSpeaker == speaker,
                        onClick = { onSelectSpeaker(speaker) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TranscriptTurnRow(
    segment: TranscriptSegment,
    speakerName: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlighted) HarmonySurfaceLow else HarmonySurface)
            .then(
                if (highlighted) Modifier.border(1.dp, HarmonyOutlineVariant, shape) else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (highlighted) 10.dp else 2.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = speakerName,
                style = LabelSm,
                color = if (segment.speaker <= 1) HarmonyOnSurface else HarmonyOnSurfaceVariant
            )
            Text(
                text = clockLabel(segment.startMs),
                style = MonoSm,
                color = if (highlighted) HarmonyBlue else HarmonyOnSurfaceVariant
            )
        }
        Text(
            text = segment.text,
            style = BodyMd,
            color = HarmonyOnSurface
        )
    }
}

@Composable
private fun FragmentSheet(
    target: FragmentTarget,
    segments: List<TranscriptSegment>,
    speakerNames: Map<Int, String>,
    player: RecordingPlayer?,
    durationMs: Long,
    onDismiss: () -> Unit,
    onSeek: (TranscriptSegment) -> Unit
) {
    val targetIndex = remember(target, segments) {
        val exact = segments.indexOfFirst { it.startMs == target.segmentStartMs }
        if (exact >= 0) {
            exact
        } else if (target.timestampMs > 0) {
            val nearest = segments.indices.minByOrNull { index ->
                kotlin.math.abs(segments[index].startMs - target.timestampMs)
            }
            nearest ?: -1
        } else {
            segments.indexOfFirst { it.startMs == target.segmentStartMs }
        }
    }
    val nearby = if (targetIndex >= 0) {
        segments.subList(
            (targetIndex - 2).coerceAtLeast(0),
            (targetIndex + 3).coerceAtMost(segments.size)
        )
    } else {
        emptyList()
    }
    val targetSegmentStart = segments.getOrNull(targetIndex)?.startMs
    BottomSheetDialog(onDismiss = onDismiss, title = target.title) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (nearby.isEmpty()) {
                Text(
                    text = "Не удалось найти фрагмент расшифровки для этого пункта.",
                    style = BodyMd,
                    color = HarmonyOnSurfaceVariant
                )
            } else {
                nearby.forEach { segment ->
                    TranscriptTurnRow(
                        segment = segment,
                        speakerName = speakerTitle(segment.speaker, speakerNames),
                        highlighted = targetSegmentStart != null &&
                            segment.startMs == targetSegmentStart,
                        onClick = { onSeek(segment) }
                    )
                }
            }
        }
        if (player != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HarmonyOutlineVariant)
            )
            AudioPlayerBar(
                player = player,
                fallbackDurationMs = durationMs,
                compact = true
            )
        }
    }
}

private fun nearestSegment(
    segments: List<TranscriptSegment>,
    timestampMs: Long?
): TranscriptSegment? {
    if (timestampMs == null || segments.isEmpty()) return null
    return segments.minByOrNull { segment ->
        kotlin.math.abs(segment.startMs - timestampMs)
    }?.takeIf { segment ->
        kotlin.math.abs(segment.startMs - timestampMs) <= 3000L ||
            segment.endMs >= timestampMs
    }
}

private fun pluralSpeakers(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod10 == 1 && mod100 != 11 -> "собеседник"
        mod10 in 2..4 && mod100 !in 12..14 -> "собеседника"
        else -> "собеседников"
    }
}

private fun parseSummary(text: String): List<SummarySection> {
    val sections = ArrayList<SummarySection>()
    var currentTitle: String? = null
    val currentLines = ArrayList<SummaryLine>()

    fun flush() {
        if (currentTitle != null || currentLines.isNotEmpty()) {
            sections += SummarySection(
                title = currentTitle.orEmpty(),
                lines = currentLines.toList()
            )
            currentLines.clear()
        }
    }

    text.lines().forEach { raw ->
        val line = raw.trim().trim('*', '#', '_').trim()
        if (line.isEmpty()) return@forEach
        val heading = detectHeading(line)
        if (heading != null) {
            flush()
            currentTitle = heading
        } else {
            val cleaned = line.trimStart('-', '•', '*', '—', ' ').trim()
            val timestampMatch = TIMESTAMP.find(cleaned)
            val timestampMs = timestampMatch?.let { parseTimestamp(it) }
            val display = if (timestampMatch != null) {
                cleaned.removeRange(timestampMatch.range).trim()
            } else {
                cleaned
            }
            if (display.isNotEmpty()) {
                currentLines += SummaryLine(display, timestampMs)
            }
        }
    }
    flush()
    return sections
}

private fun detectHeading(line: String): String? {
    val normalized = line.trimEnd(':', ' ').uppercase()
    return when (normalized) {
        "ИТОГ", "ИТОГИ", "КРАТКО" -> "Итог"
        "КТО ЗВОНИЛ" -> "Кто звонил"
        "ОСНОВНЫЕ УСЛОВИЯ" -> "Основные условия"
        "ДОГОВОРЁННОСТИ", "ДОГОВОРЕННОСТИ" -> "Договорённости"
        "ЗАДАЧИ" -> "Задачи"
        "ОТКРЫТЫЕ ВОПРОСЫ" -> "Открытые вопросы"
        "ВАЖНОЕ" -> "Важное"
        else -> if (line.endsWith(":") && line.length in 3..40 && line == line.uppercase()) {
            line.trimEnd(':').lowercase().replaceFirstChar { it.uppercase() }
        } else {
            null
        }
    }
}

private fun parseTimestamp(match: MatchResult): Long {
    val groups = match.groupValues
    return if (groups.size >= 4 && groups[3].isNotEmpty()) {
        val h = groups[1].toLongOrNull() ?: 0
        val m = groups[2].toLongOrNull() ?: 0
        val s = groups[3].toLongOrNull() ?: 0
        (h * 3600 + m * 60 + s) * 1000
    } else {
        val m = groups[1].toLongOrNull() ?: 0
        val s = groups[2].toLongOrNull() ?: 0
        (m * 60 + s) * 1000
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    manager?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private val TIMESTAMP = Regex("\\[(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})\\]")
