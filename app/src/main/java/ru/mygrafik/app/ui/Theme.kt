package ru.mygrafik.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mygrafik.app.data.ThemeMode

internal object Layout {
    val small = 4.dp
    val space = 8.dp
    val gap = 12.dp
    val inset = 16.dp
    val margin = 24.dp
    val target = 48.dp
}

internal val Terracotta = Color(0xFFD97757)
internal val OnTerracotta = Color(0xFF271C17)

private val Paper = lightColorScheme(
    primary = Color(0xFF92472E), onPrimary = Color.White,
    primaryContainer = Color(0xFFF3DED3), onPrimaryContainer = Color(0xFF552C1F),
    secondary = Color(0xFF6D6055), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE6DC), onSecondaryContainer = Color(0xFF37312A),
    background = Color(0xFFFAF8F3), onBackground = Color(0xFF302D29),
    surface = Color(0xFFFAF8F3), onSurface = Color(0xFF302D29),
    surfaceDim = Color(0xFFE7E1D8), surfaceBright = Color(0xFFFCFBF8),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF4F1EA),
    surfaceContainer = Color(0xFFEFEBE3), surfaceContainerHigh = Color(0xFFF6F3ED),
    surfaceContainerHighest = Color(0xFFE9E3D9), surfaceVariant = Color(0xFFEDE8DF),
    onSurfaceVariant = Color(0xFF696258), outline = Color(0xFF897F73),
    outlineVariant = Color(0xFFDAD3C8), surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF322F2C), inverseOnSurface = Color(0xFFF4F0E9),
    inversePrimary = Color(0xFFF2AB91), error = Color(0xFF9C352B),
)

private val Graphite = darkColorScheme(
    primary = Color(0xFFEBA58D), onPrimary = Color(0xFF3F2017),
    primaryContainer = Color(0xFF50372E), onPrimaryContainer = Color(0xFFF7D6C9),
    secondary = Color(0xFFD2C0AE), onSecondary = Color(0xFF352C24),
    secondaryContainer = Color(0xFF413A33), onSecondaryContainer = Color(0xFFF4E8DA),
    background = Color(0xFF232220), onBackground = Color(0xFFF2EDE4),
    surface = Color(0xFF232220), onSurface = Color(0xFFF2EDE4),
    surfaceDim = Color(0xFF211F1D), surfaceBright = Color(0xFF47433E),
    surfaceContainerLowest = Color(0xFF191816), surfaceContainerLow = Color(0xFF2C2A27),
    surfaceContainer = Color(0xFF32302C), surfaceContainerHigh = Color(0xFF35322E),
    surfaceContainerHighest = Color(0xFF3D3934), surfaceVariant = Color(0xFF383530),
    onSurfaceVariant = Color(0xFFC0B7AB), outline = Color(0xFF93897B),
    outlineVariant = Color(0xFF48443D), surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFEEE8DF), inverseOnSurface = Color(0xFF302D29),
    inversePrimary = Color(0xFF92472E), error = Color(0xFFFFB4A7),
)

private val Amoled = Graphite.copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
    surfaceBright = Color(0xFF252321), surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF11100F), surfaceContainer = Color(0xFF181715),
    surfaceContainerHigh = Color(0xFF1D1B19), surfaceContainerHighest = Color(0xFF252320),
    surfaceVariant = Color(0xFF1B1917), outlineVariant = Color(0xFF38342E),
)

private fun heading(size: Int, line: Int) = TextStyle(
    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal,
    fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.5).sp,
)

private val Type = Typography(
    headlineLarge = heading(36, 42), headlineMedium = heading(30, 36),
    headlineSmall = heading(24, 30), titleLarge = heading(22, 28),
)
private val Corners = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun WorkScheduleTheme(mode: ThemeMode = ThemeMode.Graphite, content: @Composable () -> Unit) {
    val scheme = when (mode) {
        ThemeMode.Light -> Paper
        ThemeMode.Graphite -> Graphite
        ThemeMode.Amoled -> Amoled
    }
    MaterialTheme(colorScheme = scheme, typography = Type, shapes = Corners, content = content)
}
