package sk.retaz.studio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Ui {
    val Bg = Color(0xFF0B0D12)
    val Surface = Color(0xFF151922)
    val Surface2 = Color(0xFF1D2230)
    val Outline = Color(0xFF2A3142)
    val Cyan = Color(0xFF22E5FF)
    val Pink = Color(0xFFFF4FA8)
    val Amber = Color(0xFFFFB020)
    val Green = Color(0xFF3DFF6E)
    val Muted = Color(0xFF8A93A6)
    val Danger = Color(0xFFFF5A5A)
}

private val scheme = darkColorScheme(
    primary = Ui.Cyan,
    onPrimary = Color(0xFF001F24),
    primaryContainer = Color(0xFF0E3A44),
    onPrimaryContainer = Color(0xFFB8F6FF),
    secondary = Ui.Pink,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF4A1430),
    onSecondaryContainer = Color(0xFFFFD6E8),
    tertiary = Ui.Amber,
    background = Ui.Bg,
    onBackground = Color(0xFFE6E9F0),
    surface = Ui.Surface,
    onSurface = Color(0xFFE6E9F0),
    surfaceVariant = Ui.Surface2,
    onSurfaceVariant = Color(0xFFB4BBCB),
    surfaceContainer = Ui.Surface,
    surfaceContainerHigh = Ui.Surface2,
    surfaceContainerHighest = Color(0xFF242A3A),
    surfaceContainerLow = Color(0xFF12151D),
    outline = Ui.Outline,
    outlineVariant = Color(0xFF232937),
    error = Ui.Danger,
)

private val typography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun RetazTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
