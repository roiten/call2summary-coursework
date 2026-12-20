package app.gigastt.demo.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.gigastt.demo.presentation.ListUiState
import app.gigastt.demo.ui.components.BodyLg
import app.gigastt.demo.ui.components.BodyMd
import app.gigastt.demo.ui.components.BodySm
import app.gigastt.demo.ui.components.ChevronIcon
import app.gigastt.demo.ui.components.EmptyState
import app.gigastt.demo.ui.components.ErrorCard
import app.gigastt.demo.ui.components.HarmonyCard
import app.gigastt.demo.ui.components.HarmonyDialog
import app.gigastt.demo.ui.components.HarmonySwitch
import app.gigastt.demo.ui.components.LoadingState
import app.gigastt.demo.ui.components.MainHeader
import app.gigastt.demo.ui.components.PillButton
import app.gigastt.demo.ui.components.PrimaryButton
import app.gigastt.demo.ui.components.RowDivider
import app.gigastt.demo.ui.components.SectionLabel
import app.gigastt.demo.ui.components.SettingsRow
import app.gigastt.demo.ui.components.SubscreenHeader
import app.gigastt.demo.ui.components.TonalButton
import app.gigastt.demo.ui.components.rememberFolderPicker
import app.gigastt.demo.ui.components.TextAction
import app.gigastt.demo.ui.formatGb
import app.gigastt.demo.ui.formatSize
import app.gigastt.demo.ui.recordsWord
import app.gigastt.demo.ui.theme.HarmonyBlue
import app.gigastt.demo.ui.theme.HarmonyCanvas
import app.gigastt.demo.ui.theme.HarmonyContainerHigh
import app.gigastt.demo.ui.theme.HarmonyError
import app.gigastt.demo.ui.theme.HarmonyInk
import app.gigastt.demo.ui.theme.HarmonyOnSurface
import app.gigastt.demo.ui.theme.HarmonyOnSurfaceVariant
import app.gigastt.demo.ui.theme.HarmonyOutlineVariant
import app.gigastt.demo.ui.theme.HarmonySurface
import app.gigastt.demo.ui.theme.HarmonyGreen
import app.gigastt.demo.ui.theme.White
import app.gigastt.demo.ui.components.TitleLg
import app.gigastt.demo.ui.components.TitleMd

@Composable
fun SettingsScreen(
    state: ListUiState,
    onFolder: () -> Unit,
    onBackground: () -> Unit,
    onModels: () -> Unit,
    onAbout: () -> Unit,
    onPrivacy: () -> Unit,
    onLicenses: () -> Unit,
    onAutoTranscribe: (Boolean) -> Unit,
    onAutoSummary: (Boolean) -> Unit,
    onClearResults: () -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    var batteryIgnored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    var showClearDialog by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        batteryIgnored = isBatteryOptimizationIgnored(context)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        MainHeader(title = "Настройки")
        if (!state.initialized) {
            LoadingState(
                message = "Загрузка настроек…",
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp)
            )
            return@Column
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            state.folderError?.let { message ->
                ErrorCard(
                    title = "Нет доступа к папке",
                    message = message,
                    onRetry = onFolder,
                    retryLabel = "Открыть"
                )
            }
            state.error?.let { message ->
                ErrorCard(
                    title = "Ошибка",
                    message = message,
                    onRetry = onDismissError,
                    retryLabel = "Скрыть"
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("Записи")
                HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    SettingsRow(
                        title = "Папка с записями",
                        subtitle = "${state.folderName.ifBlank { "Не выбрана" }} · ${state.folderFileCount} ${recordsWord(state.folderFileCount)}",
                        onClick = onFolder
                    )
                    RowDivider()
                    SettingsRow(
                        title = "Авторезюмирование для расшифрованных записей",
                        trailing = {
                            HarmonySwitch(
                                checked = state.autoSummary,
                                onCheckedChange = onAutoSummary
                            )
                        }
                    )
                    RowDivider()
                    SettingsRow(
                        title = "Сразу после звонка",
                        subtitle = "Обрабатывать новые файлы мгновенно",
                        trailing = {
                            HarmonySwitch(
                                checked = state.autoTranscribe,
                                onCheckedChange = onAutoTranscribe
                            )
                        }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("Обработка на устройстве")
                HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    SettingsRow(
                        title = "Работа в фоне",
                        subtitle = if (batteryIgnored) "Оптимизация батареи отключена" else "Оптимизация батареи включена",
                        onClick = onBackground
                    )
                    RowDivider()
                    SettingsRow(
                        title = "ИИ-модели",
                        subtitle = when {
                            state.modelsReady -> "Загружены · ${formatGb(state.llmSizeMb + 491)}"
                            state.downloading -> "Загружаются · ${((state.overallProgress ?: 0f) * 100).toInt()}%"
                            else -> "Не загружены"
                        },
                        onClick = onModels
                    )
                    RowDivider()
                    SettingsRow(
                        title = "Расшифровки и резюме",
                        subtitle = "${state.recordings.size} ${recordsWord(state.recordings.size)} · ${formatSize(state.storageBytes)} на телефоне",
                        onClick = null,
                        trailing = { Spacer(Modifier.size(20.dp)) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel("Приложение")
                HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    SettingsRow(
                        title = "О приложении",
                        subtitle = "Версия 1.0.0 · 0 сетевых запросов",
                        onClick = onAbout
                    )
                    RowDivider()
                    SettingsRow(
                        title = "Политика конфиденциальности",
                        onClick = onPrivacy
                    )
                    RowDivider()
                    SettingsRow(
                        title = "Лицензии",
                        onClick = onLicenses
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClearDialog = true }
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = "Удалить все расшифровки и резюме",
                            style = BodyLg,
                            color = HarmonyError
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showClearDialog) {
        val count = state.recordings.size
        HarmonyDialog(
            onDismiss = { showClearDialog = false },
            title = "Удалить все расшифровки и резюме?",
            message = "Будут удалены данные $count ${recordsWord(count)} (${formatSize(state.storageBytes)}). Аудиофайлы в папке записей и модели останутся.",
            confirmText = "Удалить",
            destructive = true,
            onConfirm = {
                showClearDialog = false
                onClearResults()
            }
        )
    }
}

@Composable
fun FolderSettingsScreen(
    state: ListUiState,
    onBack: () -> Unit,
    onFolderPicked: (Uri) -> Unit,
    onRefresh: () -> Unit
) {
    val pickFolder = rememberFolderPicker(onFolderPicked)
    val hasFolder = state.folderUri != null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        SubscreenHeader(title = "Папка с записями", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when {
                state.folderLoading -> LoadingState(message = "Сканируем папку…")
                !hasFolder -> {
                    EmptyState(
                        title = "Папка не выбрана",
                        message = "Выберите папку, в которую приложение «Телефон» сохраняет записи разговоров.",
                        actionLabel = "Выбрать папку",
                        onAction = { pickFolder() }
                    )
                    state.folderError?.let {
                        ErrorCard(title = "Не удалось открыть папку", message = it)
                    }
                }
                else -> {
                    state.folderError?.let {
                        ErrorCard(
                            title = "Не удалось открыть папку",
                            message = it,
                            onRetry = onRefresh
                        )
                    }
                    HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                        FolderInfoRow(
                            label = "Папка",
                            value = "${state.folderName.ifBlank { "Папка" }} · Внутренняя память"
                        )
                        RowDivider(insetStart = 16.dp)
                        FolderInfoRow(
                            label = "Файлы",
                            value = "${state.folderFileCount} ${recordsWord(state.folderFileCount)} · m4a, mp3"
                        )
                    }
                    PillButton(
                        text = "Выбрать другую папку",
                        onClick = { pickFolder() },
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = HarmonyContainerHigh,
                        contentColor = HarmonyBlue,
                        uppercase = true
                    )
                    Text(
                        text = "Приложение видит только эту папку. Уже обработанные записи повторно не расшифровываются.",
                        style = BodySm,
                        color = HarmonyOnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = BodyLg, color = HarmonyOnSurface)
        Spacer(Modifier.size(12.dp))
        Text(
            text = value,
            style = BodySm,
            color = HarmonyOnSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

fun isBatteryOptimizationIgnored(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(PowerManager::class.java)
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }.getOrDefault(false)
}

@Composable
fun BackgroundScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var ignored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        ignored = isBatteryOptimizationIgnored(context)
        loading = false
    }
    LaunchedEffect(Unit) {
        ignored = isBatteryOptimizationIgnored(context)
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        SubscreenHeader(title = "Работа в фоне", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (loading) {
                LoadingState(message = "Проверяем настройки батареи…")
            } else {
                error?.let {
                    ErrorCard(title = "Не удалось открыть настройки", message = it)
                }
                HarmonyCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Оптимизация батареи",
                                style = BodyLg,
                                color = HarmonyOnSurface
                            )
                            Text(
                                text = if (ignored) "Отключена" else "Включена",
                                style = BodySm,
                                color = if (ignored) HarmonyGreen else HarmonyOnSurfaceVariant
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(HarmonyOutlineVariant)
                        )
                        Text(
                            text = "Android может останавливать долгую обработку, чтобы экономить заряд. Чтобы записи расшифровывались без пауз, отключите для Call2Summary оптимизацию батареи.",
                            style = BodyMd,
                            color = HarmonyOnSurfaceVariant
                        )
                        Text(
                            text = "Если обработка прервётся, прогресс сохранится и она продолжится при следующем запуске.",
                            style = BodyMd,
                            color = HarmonyOnSurfaceVariant
                        )
                    }
                }
                PillButton(
                    text = if (ignored) "Оптимизация отключена" else "Отключить оптимизацию",
                    onClick = {
                        try {
                            val intent = if (ignored) {
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            } else {
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            }
                            context.startActivity(intent)
                        } catch (_: Throwable) {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            } catch (fallback: Throwable) {
                                error = "Не удалось открыть системные настройки батареи."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = HarmonyContainerHigh,
                    contentColor = HarmonyBlue,
                    uppercase = true,
                    enabled = !ignored
                )
            }
        }
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        SubscreenHeader(title = "Конфиденциальность", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    PrivacySection(
                        title = "Какие данные обрабатываются",
                        body = "Аудиофайлы записей звонков из папки, которую вы выбрали, а также созданные из них расшифровки и резюме."
                    )
                    PrivacySection(
                        title = "Где они хранятся",
                        body = "Только на вашем телефоне, в закрытой папке приложения, недоступной другим приложениям. Данные не шифруются и хранятся до удаления.",
                        dividerBefore = true
                    )
                    PrivacySection(
                        title = "Передача в интернет",
                        body = "Записи, расшифровки и резюме не передаются ни разработчику, ни третьим лицам. Интернет используется только для разовой загрузки моделей; при обработке записей приложение не выполняет сетевых запросов.",
                        dividerBefore = true
                    )
                    PrivacySection(
                        title = "Разрешения",
                        body = "Доступ к выбранной папке, уведомления о прогрессе, работа в фоне и доступ в интернет — только для загрузки моделей.",
                        dividerBefore = true
                    )
                    PrivacySection(
                        title = "Удаление",
                        body = "Вы можете удалить любую запись вместе с расшифровкой и резюме или все данные сразу в настройках. Экспорт выполняется только по вашему действию.",
                        dividerBefore = true
                    )
                    PrivacySection(
                        title = "Законность записи",
                        body = "Законы о записи разговоров различаются. Ответственность за законность записи лежит на пользователе.",
                        dividerBefore = true
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacySection(title: String, body: String, dividerBefore: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (dividerBefore) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .height(1.dp)
                    .background(HarmonyOutlineVariant)
            )
        }
        Text(text = title, style = TitleMd, color = HarmonyOnSurface)
        Spacer(Modifier.height(4.dp))
        Text(text = body, style = BodyMd, color = HarmonyOnSurfaceVariant)
    }
}

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onPrivacy: () -> Unit,
    onLicenses: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        SubscreenHeader(title = "О приложении", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(HarmonyInk),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = "Call2Summary",
                    style = TitleLg,
                    color = HarmonyOnSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    text = "Версия 1.0.0 (MVP)",
                    style = BodySm,
                    color = HarmonyOnSurfaceVariant
                )
            }
            HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                SettingsRow(title = "Политика конфиденциальности", onClick = onPrivacy)
                RowDivider()
                SettingsRow(title = "Лицензии и авторство моделей", onClick = onLicenses)
            }
            Text(
                text = "Резюме не заменяет договор и не служит доказательством. Приложение поставляется «как есть»; запись звонков выполняет системное приложение «Телефон».",
                style = BodySm,
                color = HarmonyOnSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

data class LicenseItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val header: String,
    val body: String
)

val LICENSE_ITEMS = listOf(
    LicenseItem(
        key = "gigaam",
        title = "GigaAM v3",
        subtitle = "Распознавание речи · MIT License",
        header = "MIT License · © SberDevices / GigaAM contributors",
        body = """
            Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

            The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

            THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
        """.trimIndent()
    ),
    LicenseItem(
        key = "gigastt",
        title = "gigastt",
        subtitle = "Запуск GigaAM через ONNX Runtime · MIT",
        header = "MIT License · © gigastt contributors",
        body = """
            Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

            The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

            THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
        """.trimIndent()
    ),
    LicenseItem(
        key = "qwen",
        title = "Ruadapt Qwen3 4B",
        subtitle = "Составление резюме · Apache License 2.0",
        header = "Apache License 2.0 · © Qwen / Alibaba Cloud and Ruadapt contributors",
        body = """
            Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0

            Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the specific language governing permissions and limitations under the License.

            The model weights are used locally on the user's device for summarization only.
        """.trimIndent()
    ),
    LicenseItem(
        key = "llamacpp",
        title = "llama.cpp",
        subtitle = "Запуск LLM на устройстве · MIT License",
        header = "MIT License · © The ggml authors",
        body = """
            Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

            The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

            THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
        """.trimIndent()
    ),
    LicenseItem(
        key = "sherpa",
        title = "sherpa-onnx",
        subtitle = "Разделение по собеседникам · Apache 2.0",
        header = "Apache License 2.0 · © k2-fsa / sherpa-onnx contributors",
        body = """
            Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0

            Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.

            WeSpeaker ResNet34 used for speaker diarization is distributed under its respective model license.
        """.trimIndent()
    ),
    LicenseItem(
        key = "onnxruntime",
        title = "ONNX Runtime",
        subtitle = "MIT License",
        header = "MIT License · © Microsoft Corporation",
        body = """
            Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

            The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

            THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED.
        """.trimIndent()
    ),
    LicenseItem(
        key = "icons",
        title = "Material Symbols",
        subtitle = "Иконки · Apache License 2.0",
        header = "Apache License 2.0 · © Google LLC",
        body = """
            Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0

            Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
        """.trimIndent()
    ),
    LicenseItem(
        key = "fonts",
        title = "Шрифты",
        subtitle = "Inter / Commissioner & Montserrat · SIL Open Font License 1.1",
        header = "SIL Open Font License 1.1",
        body = """
            The fonts are licensed under the SIL Open Font License, Version 1.1. They may be used, studied, modified and redistributed freely as long as they are not sold by themselves. The fonts, including derivative works, may be bundled, embedded, redistributed and/or sold with any software provided that any reserved names are not used by derivative works.

            The fonts are provided "AS IS", without warranty of any kind, express or implied, including but not limited to the warranties of merchantability, fitness for a particular purpose and noninfringement.
        """.trimIndent()
    )
)

@Composable
fun LicensesScreen(onBack: () -> Unit, onLicenseClick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        SubscreenHeader(title = "Лицензии", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                LICENSE_ITEMS.forEachIndexed { index, item ->
                    if (index > 0) RowDivider()
                    SettingsRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        onClick = { onLicenseClick(item.key) }
                    )
                }
            }
        }
    }
}

@Composable
fun LicenseDetailScreen(key: String, onBack: () -> Unit) {
    val item = LICENSE_ITEMS.firstOrNull { it.key == key }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        SubscreenHeader(
            title = item?.title ?: "Лицензия",
            subtitle = item?.subtitle,
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            HarmonyCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = item?.header ?: "",
                        style = TitleMd,
                        color = HarmonyOnSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(HarmonyOutlineVariant)
                    )
                    Text(
                        text = item?.body ?: "",
                        style = BodySm,
                        color = HarmonyOnSurfaceVariant
                    )
                }
            }
        }
    }
}
