package dev.luna.worksout.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Space = Color(0xFF06070C)
val SpaceDeep = Color(0xFF0A101C)
val Accent = Color(0xFF54C8F2)
val AccentDeep = Color(0xFF2F6FD0)
val TextPrimary = Color(0xFFF5F7FF)
val TextSecondary = Color(0xB3FFFFFF)
val TextTertiary = Color(0x73FFFFFF)
val Danger = Color(0xFFFF6B76)
val Good = Color(0xFF7BE3A4)
val Warn = Color(0xFFFFC65C)

val LunaMono = FontFamily.Monospace

private val LunaColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF03121A),
    secondary = AccentDeep,
    onSecondary = TextPrimary,
    background = Space,
    onBackground = TextPrimary,
    surface = Color(0xFF0C1320),
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF141C2B),
    onSurfaceVariant = TextSecondary,
    error = Danger,
    onError = Color(0xFF1A0407),
)

private val LunaTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
    ),
)

@Composable
fun LunaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LunaColors,
        typography = LunaTypography,
        content = content,
    )
}
