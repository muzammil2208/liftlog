package com.liftlog.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Slate palette: dark blue-grey page, raised cards with a hairline border, near-white text, red accent. */
object C {
    val Bg = Color(0xFF181B20)
    val Surface = Color(0xFF282D34)
    val Surface2 = Color(0xFF30363E)
    val Surface3 = Color(0xFF3A414B)
    val Border = Color(0xFF333841)
    val Accent = Color(0xFFE8303A)
    val AccentDim = Color(0x33E8303A)
    /** Fill behind a selected pill / tab (the accent, darkened into the slate). */
    val Select = Color(0xFF4A262B)
    /** Light pill used for primary actions, and the dark text that sits on it. */
    val Light = Color(0xFFE8EBF0)
    val OnLight = Color(0xFF181B20)
    val Text = Color(0xFFE8EBF0)
    val Text2 = Color(0xFFAFB9C6)
    val Text3 = Color(0xFF7E8894)
    val Done = Color(0xFF1F3A33)
    val Green = Color(0xFF6FD3A0)
    val Teal = Color(0xFF70D0CA)
    val Gold = Color(0xFFE8C36A)
    val Red = Color(0xFFFF5A52)
    val Warmup = Color(0xFFFFB547)
    val Drop = Color(0xFF9D8CFF)
    val Failure = Color(0xFFFF5A52)
    val Blue = Color(0xFF5AB0FF)
    val Superset = listOf(Color(0xFF9D8CFF), Color(0xFF6FD3A0), Color(0xFF5AB0FF), Color(0xFFFF6FAE), Color(0xFFE8C36A))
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
    surfaceContainerHigh = C.Surface,
    surfaceContainerHighest = C.Surface2,
    surfaceContainerLow = C.Surface,
    surfaceContainerLowest = C.Bg,
    outline = C.Surface3,
    outlineVariant = C.Border,
    error = C.Red,
)

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun LiftLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
}
