package ru.mygrafik.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val GraphiteBlue = darkColorScheme(
    primary = Color(0xFF82AEF0),
    onPrimary = Color(0xFF17243A),
    primaryContainer = Color(0xFF293D58),
    onPrimaryContainer = Color(0xFFD5E5FF),
    background = Color(0xFF1C1F22),
    onBackground = Color(0xFFEDF0F3),
    surface = Color(0xFF1C1F22),
    onSurface = Color(0xFFEDF0F3),
    surfaceVariant = Color(0xFF272C32),
    onSurfaceVariant = Color(0xFFADB6C4),
    surfaceContainer = Color(0xFF272C32),
    surfaceContainerHigh = Color(0xFF30363E),
    outline = Color(0xFF748093),
    outlineVariant = Color(0xFF363E48),
    error = Color(0xFFFFB4AB),
)

private val AmoledBlue = GraphiteBlue.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF171717),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF0D0D0D),
    surfaceContainerHigh = Color(0xFF141414),
    surfaceContainerHighest = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFF101010),
    outlineVariant = Color(0xFF292929),
    surfaceTint = Color.Transparent,
)

@Composable
fun WorkScheduleTheme(amoled: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (amoled) AmoledBlue else GraphiteBlue, typography = Typography(), content = content)
}
