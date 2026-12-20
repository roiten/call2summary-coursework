package app.gigastt.demo.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.gigastt.demo.presentation.ListUiState
import app.gigastt.demo.ui.components.AppLogo
import app.gigastt.demo.ui.components.BodyLg
import app.gigastt.demo.ui.components.BodyMd
import app.gigastt.demo.ui.components.BodySm
import app.gigastt.demo.ui.components.ErrorCard
import app.gigastt.demo.ui.components.HarmonyCard
import app.gigastt.demo.ui.components.HarmonyCheckbox
import app.gigastt.demo.ui.components.HarmonyDialog
import app.gigastt.demo.ui.components.HarmonyProgressBar
import app.gigastt.demo.ui.components.IconCircleButton
import app.gigastt.demo.ui.components.HeadlineLg
import app.gigastt.demo.ui.components.LabelSm
import app.gigastt.demo.ui.components.LoadingState
import app.gigastt.demo.ui.components.PillButton
import app.gigastt.demo.ui.components.PrimaryButton
import app.gigastt.demo.ui.components.RowDivider
import app.gigastt.demo.ui.components.StatusBadge
import app.gigastt.demo.ui.components.TonalButton
import app.gigastt.demo.ui.components.rememberFolderPicker
import app.gigastt.demo.ui.formatGb
import app.gigastt.demo.ui.recordsWord
import app.gigastt.demo.ui.theme.HarmonyBlue
import app.gigastt.demo.ui.theme.HarmonyCanvas
import app.gigastt.demo.ui.theme.HarmonyContainerHigh
import app.gigastt.demo.ui.theme.HarmonyError
import app.gigastt.demo.ui.theme.HarmonyGreen
import app.gigastt.demo.ui.theme.HarmonyOnSurface
import app.gigastt.demo.ui.theme.HarmonyOnSurfaceVariant
import app.gigastt.demo.ui.theme.HarmonyOutlineVariant
import app.gigastt.demo.ui.theme.HarmonySurface
import app.gigastt.demo.ui.theme.White
import app.gigastt.demo.ui.components.LabelLg
import kotlin.math.roundToInt

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppLogo()
                Text(text = "Call2Summary", style = LabelSm, color = HarmonyOnSurfaceVariant)
                Text(
                    text = "Резюме по вашим звонкам",
                    style = app.gigastt.demo.ui.components.HeadlineLg,
                    color = HarmonyOnSurface
                )
            }
            Spacer(Modifier.height(32.dp))
            HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                FeatureRow(
                    icon = Icons.Outlined.Lock,
                    title = "Всё остаётся на телефоне",
                    subtitle = "Работает без интернета"
                )
                RowDivider()
                FeatureRow(
                    icon = Icons.Outlined.Group,
                    title = "Кто что сказал",
                    subtitle = "Реплики разделены по собеседникам"
                )
                RowDivider()
                FeatureRow(
                    icon = Icons.Outlined.Summarize,
                    title = "Даты, суммы, адреса",
                    subtitle = "Детали разговора собраны в резюме"
                )
            }
        }
        Column(modifier = Modifier.padding(top = 24.dp)) {
            PrimaryButton(text = "Начать", onClick = onStart)
        }
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = HarmonyOnSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
        )
        Spacer(Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = BodyLg,
                color = HarmonyOnSurface,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = BodySm,
                color = HarmonyOnSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
fun ConsentScreen(
    state: ListUiState,
    onBack: () -> Unit,
    onConsent: (Boolean) -> Unit,
    onContinue: () -> Unit,
    onPrivacy: () -> Unit
) {
    var checked by rememberSaveable { mutableStateOf(true) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            OnboardingHeader(onBack = onBack, step = "Шаг 1 из 3")
            Spacer(Modifier.height(20.dp))
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Прежде чем начать",
                    style = app.gigastt.demo.ui.components.HeadlineLg,
                    color = HarmonyOnSurface
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Законы о записи разговоров различаются. За законность записи отвечаете вы, а приложение только обрабатывает файлы, которые уже есть на телефоне.",
                    style = BodyMd,
                    color = HarmonyOnSurfaceVariant
                )
            }
            Spacer(Modifier.height(20.dp))
            HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                FeatureRow(
                    icon = Icons.Outlined.Smartphone,
                    title = "Обработка только на устройстве",
                    subtitle = "Разработчик не получает доступа ни к записям, ни к результатам"
                )
                RowDivider()
                FeatureRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "Резюме составляет ИИ",
                    subtitle = "Оно может ошибаться — каждый пункт ведёт к фрагменту расшифровки"
                )
                RowDivider()
                FeatureRow(
                    icon = Icons.Outlined.Gavel,
                    title = "Резюме — не договор",
                    subtitle = "Не служит доказательством и не даёт юридических оценок"
                )
            }
            if (state.error != null) {
                Spacer(Modifier.height(16.dp))
                ErrorCard(message = state.error, title = "Ошибка сохранения")
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                HarmonyCheckbox(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.size(12.dp))
                Text(
                    text = "Я понимаю, что сам отвечаю за законность записи разговоров",
                    style = BodyMd,
                    color = HarmonyOnSurface
                )
            }
            PrimaryButton(
                text = "Продолжить",
                enabled = checked,
                onClick = {
                    onConsent(true)
                    onContinue()
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    app.gigastt.demo.ui.components.TextAction(
                        text = "Политика конфиденциальности",
                        onClick = onPrivacy,
                        uppercase = false,
                        color = HarmonyOnSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingHeader(onBack: () -> Unit, step: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconCircleButton(
            icon = Icons.Outlined.ArrowBack,
            contentDescription = "Назад",
            onClick = onBack
        )
        Text(text = step, style = LabelSm, color = HarmonyOnSurfaceVariant)
    }
}

@Composable
fun FolderScreen(
    state: ListUiState,
    onBack: () -> Unit,
    onFolderPicked: (android.net.Uri) -> Unit,
    onContinue: () -> Unit,
    onRefresh: () -> Unit
) {
    val pickFolder = rememberFolderPicker(onFolderPicked)
    val hasFolder = state.folderUri != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            OnboardingHeader(onBack = onBack, step = "Шаг 2 из 3")
            Spacer(Modifier.height(20.dp))
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Где хранятся записи?",
                    style = app.gigastt.demo.ui.components.HeadlineLg,
                    color = HarmonyOnSurface
                )
                if (!hasFolder) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Укажите папку, в которую приложение «Телефон» сохраняет записи разговоров. Новые файлы будут расшифровываться автоматически.",
                        style = BodyMd,
                        color = HarmonyOnSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            if (state.folderLoading) {
                LoadingState(message = "Сканируем папку…")
            } else if (hasFolder) {
                HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.folderName.ifBlank { "Папка с записями" },
                            style = BodyLg,
                            color = HarmonyOnSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Внутренняя память",
                            style = BodySm,
                            color = HarmonyOnSurfaceVariant
                        )
                    }
                    RowDivider(insetStart = 0.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Найдено ${state.folderFileCount} ${recordsWord(state.folderFileCount)}",
                            style = BodyMd,
                            color = HarmonyOnSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(text = "m4a, mp3")
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Обычно это Recordings/Call или MIUI/sound_recorder/call_rec. Если записей нет — включите запись звонков в приложении «Телефон».",
                    style = BodySm,
                    color = HarmonyOnSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            } else {
                HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Приложение получит доступ только к выбранной папке — без разрешения «доступ ко всем файлам».",
                        style = BodySm,
                        color = HarmonyOnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
            if (state.folderError != null) {
                Spacer(Modifier.height(16.dp))
                ErrorCard(
                    title = "Не удалось открыть папку",
                    message = state.folderError,
                    onRetry = if (hasFolder) onRefresh else null
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasFolder) {
                PrimaryButton(
                    text = "Далее",
                    loading = state.folderLoading,
                    onClick = onContinue
                )
                TonalButton(
                    text = "Выбрать другую папку",
                    onClick = { pickFolder() }
                )
            } else {
                PrimaryButton(
                    text = "Выбрать папку с записями",
                    onClick = { pickFolder() }
                )
            }
        }
    }
}

@Composable
fun ModelsScreen(
    state: ListUiState,
    onBack: (() -> Unit)?,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onContinue: (() -> Unit)?,
    step: String? = "Шаг 3 из 3",
    showNotificationDialog: Boolean = true
) {
    val context = LocalContext.current
    var notificationAsked by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { notificationAsked = true }

    val needsPermission = showNotificationDialog &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED &&
        !notificationAsked

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            if (onBack != null) {
                OnboardingHeader(onBack = onBack, step = step.orEmpty())
            }
            Spacer(Modifier.height(if (onBack != null) 20.dp else 8.dp))
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Загрузка моделей",
                    style = app.gigastt.demo.ui.components.HeadlineLg,
                    color = HarmonyOnSurface
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Нужно один раз — около 3 ГБ. После загрузки приложение работает без интернета.",
                    style = BodyMd,
                    color = HarmonyOnSurfaceVariant
                )
            }
            Spacer(Modifier.height(20.dp))

            if (!state.initialized && !state.downloading) {
                LoadingState(message = "Проверяем модели…")
            } else {
                if (state.downloadError != null) {
                    ErrorCard(
                        title = "Загрузка прервалась",
                        message = state.downloadError,
                        onRetry = onDownload,
                        retryLabel = "Повторить"
                    )
                    Spacer(Modifier.height(12.dp))
                }

                if (state.downloadError == null &&
                    (state.downloading || state.modelsReady || (state.overallProgress ?: 0f) > 0f)
                ) {
                    val overall = state.overallProgress ?: 0f
                    val totalGb = (state.speechSizeMb.toDouble() + state.llmSizeMb.toDouble()) / 1024.0
                    val loadedGb = totalGb * overall.coerceIn(0f, 1f)
                    val remainingMinutes = ((totalGb - loadedGb) * 1024.0 / 5.0).roundToInt().coerceAtLeast(1)
                    HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = String.format("%.1f", loadedGb).replace('.', ',') +
                                        " из " + String.format("%.1f", totalGb).replace('.', ',') + " ГБ",
                                    style = BodyMd,
                                    color = HarmonyOnSurface
                                )
                                Text(
                                    text = when {
                                        state.modelsReady -> "Готово"
                                        state.downloading -> "осталось ~$remainingMinutes мин"
                                        state.downloadProgress.contains("приостановлена", true) -> "Пауза"
                                        else -> ""
                                    },
                                    style = BodySm,
                                    color = HarmonyOnSurfaceVariant
                                )
                            }
                            HarmonyProgressBar(progress = overall, color = HarmonyBlue)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                    ModelRow(
                        title = "Распознавание речи",
                        subtitle = "GigaAM v3 · 449 МБ",
                        ready = state.speechReady,
                        progress = state.speechProgress,
                        downloading = state.downloading
                    )
                    RowDivider()
                    ModelRow(
                        title = "Разделение по собеседникам",
                        subtitle = "Диаризация · 42 МБ",
                        ready = state.speechReady,
                        progress = state.speechProgress,
                        downloading = state.downloading
                    )
                    RowDivider()
                    ModelRow(
                        title = "Составление резюме",
                        subtitle = "Ruadapt Qwen3 4B · ${formatGb(state.llmSizeMb)}",
                        ready = state.llmReady,
                        progress = state.llmProgress,
                        downloading = state.downloading
                    )
                }

                if (state.downloadProgress.isNotBlank() && !state.downloading && !state.modelsReady) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = state.downloadProgress,
                        style = BodySm,
                        color = HarmonyOnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            when {
                state.downloading -> TonalButton(
                    text = "Приостановить",
                    onClick = onPause
                )
                state.modelsReady && onContinue != null -> PrimaryButton(
                    text = "Продолжить",
                    onClick = onContinue
                )
                state.modelsReady -> PrimaryButton(
                    text = "Готово",
                    onClick = { onBack?.invoke() }
                )
                state.downloadError != null -> PrimaryButton(
                    text = "Повторить загрузку",
                    onClick = onDownload
                )
                state.downloadProgress.contains("приостановлена", true) ||
                    ((state.overallProgress ?: 0f) > 0f && !state.modelsReady) -> PrimaryButton(
                    text = "Продолжить загрузку",
                    onClick = onDownload
                )
                else -> PrimaryButton(
                    text = "Загрузить модели",
                    onClick = onDownload
                )
            }
        }
    }

    if (needsPermission && !notificationAsked) {
        HarmonyDialog(
            onDismiss = { notificationAsked = true },
            title = "Разрешить приложению Call2Summary отправлять уведомления?",
            message = "Уведомление показывает прогресс загрузки и расшифровки, пока приложение работает в фоне.",
            confirmText = "Разрешить",
            onConfirm = {
                notificationAsked = true
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            dismissText = "Отмена"
        )
    }
}

@Composable
private fun ModelRow(
    title: String,
    subtitle: String,
    ready: Boolean,
    progress: Float?,
    downloading: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = BodyLg, color = HarmonyOnSurface)
            Text(
                text = subtitle,
                style = BodySm,
                color = HarmonyOnSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(Modifier.size(12.dp))
        when {
            ready -> Text(text = "Готово", style = LabelSm, color = HarmonyGreen)
            progress != null && progress > 0f ->
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = LabelSm,
                    color = HarmonyOnSurfaceVariant
                )
            downloading -> Text(text = "Загрузка…", style = LabelSm, color = HarmonyOnSurfaceVariant)
            else -> Text(text = "Ожидает", style = LabelSm, color = HarmonyOnSurfaceVariant)
        }
    }
}
