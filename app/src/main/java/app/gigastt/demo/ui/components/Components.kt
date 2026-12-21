package app.gigastt.demo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import app.gigastt.demo.RecordingPlayer
import app.gigastt.demo.domain.model.Recording
import app.gigastt.demo.domain.model.RecordingStatus
import app.gigastt.demo.domain.usecase.ProcessingProgress
import app.gigastt.demo.domain.usecase.ProcessingStage
import app.gigastt.demo.presentation.MainTab
import app.gigastt.demo.ui.clockLabel
import app.gigastt.demo.ui.dayNumber
import app.gigastt.demo.ui.dayOfWeekShort
import app.gigastt.demo.ui.firstLine
import app.gigastt.demo.ui.formatSize
import app.gigastt.demo.ui.listDateLabel
import app.gigastt.demo.ui.theme.HarmonyAmber
import app.gigastt.demo.ui.theme.HarmonyBlue
import app.gigastt.demo.ui.theme.HarmonyCanvas
import app.gigastt.demo.ui.theme.HarmonyContainer
import app.gigastt.demo.ui.theme.HarmonyContainerHigh
import app.gigastt.demo.ui.theme.HarmonyContainerHighest
import app.gigastt.demo.ui.theme.HarmonyError
import app.gigastt.demo.ui.theme.HarmonyGreen
import app.gigastt.demo.ui.theme.HarmonyInk
import app.gigastt.demo.ui.theme.HarmonyOnSurface
import app.gigastt.demo.ui.theme.HarmonyOnSurfaceVariant
import app.gigastt.demo.ui.theme.HarmonyOutline
import app.gigastt.demo.ui.theme.HarmonyOutlineVariant
import app.gigastt.demo.ui.theme.HarmonyOverlay
import app.gigastt.demo.ui.theme.HarmonyPrimaryContainer
import app.gigastt.demo.ui.theme.HarmonySurface
import app.gigastt.demo.ui.theme.HarmonySurfaceLow
import app.gigastt.demo.ui.theme.InterFamily
import app.gigastt.demo.ui.theme.White

// ---- Типографика (Call2Sum Harmony) ----
val HeadlineLg = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 28.sp,
    lineHeight = 36.sp
)
val HeadlineMd = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 22.sp,
    lineHeight = 28.sp
)
val TitleLg = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 18.sp,
    lineHeight = 24.sp
)
val TitleMd = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
    lineHeight = 22.sp
)
val BodyLg = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp
)
val BodyMd = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp
)
val BodySm = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.1.sp
)
val LabelLg = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.1.sp
)
val LabelSm = TextStyle(
    fontFamily = InterFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp
)
val MonoSm = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp
)

@Composable
fun AppLogo(modifier: Modifier = Modifier, size: Dp = 48.dp, iconSize: Dp = 26.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(HarmonySurface)
            .border(1.dp, HarmonyOutlineVariant, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.GraphicEq,
            contentDescription = null,
            tint = HarmonyOnSurface,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun MainHeader(
    title: String,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarmonySurface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = HeadlineLg,
                color = HarmonyOnSurface,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

@Composable
fun SubscreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarmonySurface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconCircleButton(
                    icon = Icons.Outlined.ArrowBack,
                    contentDescription = "Назад",
                    onClick = onBack,
                    size = 44.dp
                )
            } else {
                Spacer(Modifier.width(8.dp))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp, end = 4.dp)
            ) {
                Text(
                    text = title,
                    style = HeadlineMd,
                    color = HarmonyOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = BodySm,
                        color = HarmonyOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HarmonyOutlineVariant)
        )
    }
}

@Composable
fun IconCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = HarmonyOnSurface,
    container: Color = Color.Transparent,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun FourDotsIcon(
    modifier: Modifier = Modifier,
    color: Color = HarmonyOnSurface,
    dotRadius: Dp = 1.6.dp
) {
    Canvas(modifier = modifier.size(18.dp)) {
        val r = dotRadius.toPx()
        val positions = listOf(
            Offset(size.width * 0.25f, size.height * 0.25f),
            Offset(size.width * 0.75f, size.height * 0.25f),
            Offset(size.width * 0.25f, size.height * 0.75f),
            Offset(size.width * 0.75f, size.height * 0.75f)
        )
        positions.forEach { center ->
            drawCircle(color = color, radius = r, center = center)
        }
    }
}

@Composable
fun FourDotsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = Color.Transparent,
    tint: Color = HarmonyOnSurface,
    contentDescription: String = "Меню записи"
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        FourDotsIcon(color = tint)
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = HarmonyBlue,
    contentColor: Color = White,
    enabled: Boolean = true,
    loading: Boolean = false,
    uppercase: Boolean = false,
    height: Dp = 44.dp
) {
    val alpha = if (enabled && !loading) 1f else 0.45f
    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(containerColor.copy(alpha = if (enabled) 1f else 0.45f))
            .clickable(
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Text(
                text = if (uppercase) text.uppercase() else text,
                style = LabelLg,
                color = contentColor.copy(alpha = alpha),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    PillButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        containerColor = HarmonyBlue,
        contentColor = White,
        enabled = enabled,
        loading = loading
    )
}

@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = HarmonyInk
) {
    PillButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        containerColor = HarmonyContainerHigh,
        contentColor = contentColor,
        enabled = enabled
    )
}

@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = HarmonyBlue,
    enabled: Boolean = true,
    uppercase: Boolean = true
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (uppercase) text.uppercase() else text,
            style = LabelLg,
            color = if (enabled) color else color.copy(alpha = 0.4f)
        )
    }
}

@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = HarmonyContainerHigh,
    contentColor: Color = HarmonyOnSurfaceVariant
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = LabelSm,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun HarmonyCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(HarmonySurface),
        content = content
    )
}

@Composable
fun RowDivider(modifier: Modifier = Modifier, insetStart: Dp = 16.dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = insetStart)
            .height(1.dp)
            .background(HarmonyOutlineVariant)
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LabelSm,
        color = HarmonyOnSurfaceVariant,
        modifier = modifier.padding(horizontal = 8.dp)
    )
}

@Composable
fun HarmonySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 24.dp)
            .clip(CircleShape)
            .background(if (checked) HarmonyBlue else HarmonyContainerHighest)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(White)
        )
    }
}

@Composable
fun HarmonyCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (checked) HarmonyBlue else Color.Transparent)
            .border(
                width = if (checked) 0.dp else 1.5.dp,
                color = if (checked) HarmonyBlue else HarmonyOutline,
                shape = RoundedCornerShape(4.dp)
            )
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Canvas(Modifier.size(12.dp)) {
                val stroke = 2.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width * 0.15f, size.height * 0.55f)
                    lineTo(size.width * 0.42f, size.height * 0.8f)
                    lineTo(size.width * 0.88f, size.height * 0.22f)
                }
                drawPath(
                    path = path,
                    color = White,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = stroke,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }
        }
    }
}

@Composable
fun HarmonyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(HarmonySurfaceLow)
            .border(1.dp, HarmonyOutlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, style = BodyMd, color = HarmonyOnSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = BodyMd.copy(color = HarmonyOnSurface),
            cursorBrush = SolidColor(HarmonyBlue),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    titleColor: Color = HarmonyOnSurface,
    trailing: @Composable () -> Unit = { ChevronIcon() }
) {
    val interactive = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(interactive)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = BodyLg, color = titleColor)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = BodySm,
                    color = HarmonyOnSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
fun ChevronIcon() {
    Icon(
        imageVector = Icons.Outlined.ChevronRight,
        contentDescription = null,
        tint = HarmonyOnSurfaceVariant,
        modifier = Modifier.size(20.dp)
    )
}

@Composable
fun HarmonyProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier,
    trackColor: Color = HarmonyContainerHigh,
    color: Color = HarmonyBlue
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        if (progress != null) {
            val fraction = progress.coerceIn(0f, 1f)
            if (fraction > 0f) {
                drawRoundRect(
                    color = color,
                    size = Size(size.width * fraction, size.height),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CircularProgressIndicator(
            color = HarmonyBlue,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = message,
            style = BodyMd,
            color = HarmonyOnSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ErrorCard(
    message: String,
    modifier: Modifier = Modifier,
    title: String = "Не удалось выполнить действие",
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "Повторить"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HarmonySurface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = BodyLg, color = HarmonyError)
            Text(
                text = message,
                style = BodySm,
                color = HarmonyOnSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (onRetry != null) {
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(HarmonyContainerHigh)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = retryLabel.uppercase(),
                    style = LabelLg,
                    color = HarmonyBlue
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionContainer: Color = HarmonyContainerHigh,
    actionContent: Color = HarmonyBlue
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = title, style = TitleLg, color = HarmonyOnSurface, textAlign = TextAlign.Center)
        Text(
            text = message,
            style = BodyMd,
            color = HarmonyOnSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(2.dp))
            PillButton(
                text = actionLabel,
                onClick = onAction,
                containerColor = actionContainer,
                contentColor = actionContent,
                uppercase = true,
                height = 40.dp
            )
        }
    }
}

@Composable
fun HarmonyDialog(
    onDismiss: () -> Unit,
    title: String,
    message: String? = null,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String = "Отмена",
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HarmonyOverlay),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(HarmonySurface)
                    .padding(top = 20.dp, bottom = 8.dp, start = 20.dp, end = 20.dp)
            ) {
                Text(
                    text = title,
                    style = TitleLg,
                    color = HarmonyOnSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!message.isNullOrBlank()) {
                    Text(
                        text = message,
                        style = BodyMd,
                        color = HarmonyOnSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    content = content
                )
                Box(
                    Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HarmonyOutlineVariant)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(role = Role.Button, onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dismissText.uppercase(),
                            style = LabelLg,
                            color = HarmonyBlue
                        )
                    }
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(HarmonyOutlineVariant)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(
                                enabled = confirmEnabled,
                                role = Role.Button,
                                onClick = onConfirm
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmText.uppercase(),
                            style = LabelLg,
                            color = if (confirmEnabled) {
                                if (destructive) HarmonyError else HarmonyBlue
                            } else {
                                HarmonyOnSurfaceVariant.copy(alpha = 0.45f)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BottomSheetDialog(
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HarmonyOverlay),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.78f)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(HarmonySurface)
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(HarmonyContainerHighest)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = TitleMd,
                        color = HarmonyOnSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconCircleButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Закрыть",
                        onClick = onDismiss,
                        size = 36.dp,
                        iconSize = 20.dp,
                        tint = HarmonyOnSurfaceVariant
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HarmonyOutlineVariant)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    content = content
                )
            }
        }
    }
}

@Composable
fun RecordingRow(
    recording: Recording,
    progress: ProcessingProgress?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val failed = recording.status == RecordingStatus.FAILED
    val titleColor = if (failed) HarmonyError else HarmonyOnSurface
    val (badgeText, badgeBackground, badgeColor) = rowBadge(recording, progress)
    val preview = when {
        progress != null -> ""
        failed -> "Файл повреждён"
        else -> recording.preview
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = recording.title.ifBlank { "Запись" },
                    style = BodyLg,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (recording.isFavourite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "В избранном",
                        tint = HarmonyAmber,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(text = badgeText, background = badgeBackground, contentColor = badgeColor)
                if (preview.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = preview,
                        style = BodySm,
                        color = HarmonyOnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = listDateLabel(recording.date),
                style = BodySm,
                color = HarmonyOnSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Подробнее",
                    tint = HarmonyOnSurface,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

private fun rowBadge(
    recording: Recording,
    progress: ProcessingProgress?
): Triple<String, Color, Color> {
    if (progress != null) {
        val percent = progress.percent
        val text = when (progress.stage) {
            ProcessingStage.Transcribing ->
                if (percent != null) "Расшифровка $percent%" else "Расшифровка…"
            ProcessingStage.Summarizing ->
                if (percent != null) "Резюмирование $percent%" else "Резюмирование…"
        }
        return Triple(text, HarmonyContainerHigh, HarmonyOnSurfaceVariant)
    }
    return when (recording.status) {
        RecordingStatus.NEW -> Triple("В очереди на обработку", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
        RecordingStatus.PROCESSING -> Triple("Обработка…", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
        RecordingStatus.FAILED -> Triple("ERR", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
        RecordingStatus.DONE -> when {
            recording.hasSummary -> Triple("Резюме", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
            recording.hasTranscript -> Triple("Транскрипт", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
            else -> Triple("Готово", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
        }
        else -> Triple("Готово", HarmonyContainerHigh, HarmonyOnSurfaceVariant)
    }
}

@Composable
fun WeekStrip(
    days: List<Long>,
    selectedDayKey: Int?,
    daysWithRecordings: Set<Int>,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HarmonySurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            days.forEach { dayStart ->
                val key = app.gigastt.demo.ui.dayKey(dayStart)
                val selected = selectedDayKey == key
                val hasItems = key in daysWithRecordings
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelect(dayStart) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = dayOfWeekShort(dayStart),
                        style = LabelSm,
                        color = if (selected) HarmonyOnSurface else HarmonyOnSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) HarmonyContainerHighest else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dayNumber(dayStart),
                            style = if (selected) LabelLg else LabelLg,
                            color = HarmonyOnSurface
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasItems) HarmonyOnSurfaceVariant else Color.Transparent
                            )
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HarmonyOutlineVariant)
        )
    }
}

@Composable
fun BottomNav(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HarmonySurfaceLow)
            .navigationBarsPadding()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HarmonyOutlineVariant)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(
                label = "Записи",
                icon = Icons.Outlined.Call,
                active = selected == MainTab.Recordings,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(MainTab.Recordings) }
            )
            NavItem(
                label = "Избранное",
                icon = Icons.Outlined.Star,
                active = selected == MainTab.Favourites,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(MainTab.Favourites) }
            )
            NavItem(
                label = "Настройки",
                icon = Icons.Outlined.Settings,
                active = selected == MainTab.Settings,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(MainTab.Settings) }
            )
        }
    }
}

@Composable
private fun NavItem(
    label: String,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (active) HarmonyBlue else HarmonyOnSurfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(text = label, style = LabelSm, color = tint)
    }
}

@Composable
fun AudioPlayerBar(
    player: RecordingPlayer,
    fallbackDurationMs: Long,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val duration = maxOf(player.durationMs.toLong(), fallbackDurationMs, 1L)
    val progress = (player.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HarmonySurface)
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = clockLabel(player.positionMs.toLong()),
                style = MonoSm,
                color = HarmonyOnSurfaceVariant
            )
            HarmonyProgressBar(progress = progress, modifier = Modifier.weight(1f))
            Text(
                text = clockLabel(duration),
                style = MonoSm,
                color = HarmonyOnSurfaceVariant
            )
        }
        if (player.error != null) {
            Text(
                text = player.error ?: "",
                style = BodySm,
                color = HarmonyError,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconCircleButton(
                icon = Icons.Outlined.Replay10,
                contentDescription = "Назад на 10 секунд",
                onClick = { player.skip(-10_000L) },
                size = 40.dp,
                tint = HarmonyOnSurface
            )
            Spacer(Modifier.width(20.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(HarmonyBlue)
                    .clickable(role = Role.Button, onClick = { player.toggle() }),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (player.isPlaying) "Пауза" else "Воспроизвести",
                    tint = White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(20.dp))
            IconCircleButton(
                icon = Icons.Outlined.Forward10,
                contentDescription = "Вперёд на 10 секунд",
                onClick = { player.skip(10_000L) },
                size = 40.dp,
                tint = HarmonyOnSurface
            )
        }
    }
}

@Composable
fun PlayerFooter(player: RecordingPlayer, fallbackDurationMs: Long) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarmonySurface)
            .navigationBarsPadding()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HarmonyOutlineVariant)
        )
        AudioPlayerBar(player = player, fallbackDurationMs = fallbackDurationMs)
    }
}

@Composable
fun SpeakerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) HarmonyPrimaryContainer else HarmonyContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = LabelSm,
            color = if (selected) HarmonyInk else HarmonyOnSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
fun FolderIconBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(HarmonyContainer)
            .border(1.dp, HarmonyOutlineVariant, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = HarmonyOnSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}
