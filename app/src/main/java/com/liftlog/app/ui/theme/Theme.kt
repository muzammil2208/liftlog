package com.liftlog.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object C {
    val Bg = Color(0xFF0B0B0D)
    val Surface = Color(0xFF17171A)
    val Surface2 = Color(0xFF232327)
    val Surface3 = Color(0xFF2E2E33)
    val Accent = Color(0xFFE8303A)
    val AccentDim = Color(0x33E8303A)
    val Text = Color(0xFFF4F4F5)
    val Text2 = Color(0xFF9C9CA3)
    val Text3 = Color(0xFF66666D)
    val Done = Color(0xFF1F3A26)
    val Green = Color(0xFF34C759)
    val Gold = Color(0xFFFFC53D)
    val Red = Color(0xFFFF453A)
    val Warmup = Color(0xFFFFB020)
    val Drop = Color(0xFF8E7CFF)
    val Failure = Color(0xFFFF453A)
    val Blue = Color(0xFF4DA3FF)
    val Superset = listOf(Color(0xFF8E7CFF), Color(0xFF34C759), Color(0xFF4DA3FF), Color(0xFFFF5FA2), Color(0xFFFFC53D))
}

private val scheme = darkColorScheme(
    primary = C.Accent,
    onPrimary = Color.White,
    secondary = C.Accent,
    background = C.Bg,
    onBackground = C.Text,
    surface = C.Bg,
    onSurface = C.Text,
    surfaceVariant = C.Surface,
    onSurfaceVariant = C.Text2,
    surfaceContainer = C.Surface,
    surfaceContainerHigh = C.Surface2,
    surfaceContainerHighest = C.Surface3,
    surfaceContainerLow = C.Surface,
    outline = C.Surface3,
    outlineVariant = C.Surface2,
    error = C.Red,
)

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun LiftLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
