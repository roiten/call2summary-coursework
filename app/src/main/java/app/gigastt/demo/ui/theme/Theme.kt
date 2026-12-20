package app.gigastt.demo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gigastt.demo.R

// Палитра Call2Sum Harmony: монохромная основа, синий — только для акцентов навигации/прогресса.
val HarmonyBlue = Color(0xFF0A59F7)
val HarmonyCanvas = Color(0xFFF5F5F7)
val HarmonyGreen = Color(0xFF237A47)
val HarmonyGreenSoft = Color(0xFFE6F4EC)
val HarmonyAmber = Color(0xFFB25E09)
val HarmonyAmberSoft = Color(0xFFFEF3E6)
val HarmonyInk = Color(0xFF1A1A1A)
val HarmonySurface = Color(0xFFFFFFFF)
val HarmonySurfaceLow = Color(0xFFF7F7F8)
val HarmonyContainer = Color(0xFFF1F2F4)
val HarmonyContainerHigh = Color(0xFFE6E8EB)
val HarmonyContainerHighest = Color(0xFFDCDFE4)
val HarmonyOnSurface = Color(0xFF141414)
val HarmonyOnSurfaceVariant = Color(0xFF5C5F66)
val HarmonyOutline = Color(0xFF70737B)
val HarmonyOutlineVariant = Color(0xFFE5E7EB)
val HarmonyError = Color(0xFFBA1A1A)
val HarmonyErrorContainer = Color(0xFFFFDAD6)
val HarmonyOnErrorContainer = Color(0xFF93000A)
val HarmonyPrimaryContainer = Color(0xFFEAECEF)
val HarmonyOverlay = Color(0x59000000)
val White = Color(0xFFFFFFFF)

val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val HarmonyTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
        lineHeight = 44.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

private val HarmonyColors = lightColorScheme(
    primary = HarmonyInk,
    onPrimary = Color.White,
    primaryContainer = HarmonyPrimaryContainer,
    onPrimaryContainer = HarmonyInk,
    secondary = HarmonyOnSurfaceVariant,
    onSecondary = Color.White,
    secondaryContainer = HarmonyContainer,
    onSecondaryContainer = HarmonyInk,
    tertiary = HarmonyBlue,
    background = HarmonyCanvas,
    onBackground = HarmonyOnSurface,
    surface = HarmonySurface,
    onSurface = HarmonyOnSurface,
    surfaceVariant = HarmonyContainerHigh,
    onSurfaceVariant = HarmonyOnSurfaceVariant,
    outline = HarmonyOutline,
    outlineVariant = HarmonyOutlineVariant,
    error = HarmonyError,
    onError = Color.White,
    errorContainer = HarmonyErrorContainer,
    onErrorContainer = HarmonyOnErrorContainer
)

private val HarmonyShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun Call2SummaryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HarmonyColors,
        typography = HarmonyTypography,
        shapes = HarmonyShapes,
        content = content
    )
}
