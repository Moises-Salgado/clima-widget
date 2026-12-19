package cl.moises.climawidget.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/* Paleta de la app: vidrio claro sobre el cielo animado, con acento amarillo brillante. */
val Accent = Color(0xFFFFD45C)
val AccentDeep = Color(0xFFFFA43A)
val AccentLight = Color(0xFFFFE9A6)
val OnAccent = Color(0xFF3B2A00)
val RainBlue = Color(0xFF9AD8FF)
val TextSoft = Color.White.copy(alpha = 0.82f)
val TextFaint = Color.White.copy(alpha = 0.64f)
val GoodGreen = Color(0xFF7BE0A0)
val WarnAmber = Color(0xFFFFB547)
val DialogBg = Color(0xFF1B2D4B)

private val TextShadow = Shadow(color = Color.Black.copy(alpha = 0.28f), offset = Offset(0f, 2f), blurRadius = 8f)

private val Scheme = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentDeep,
    onPrimaryContainer = OnAccent,
    secondary = RainBlue,
    onSecondary = Color(0xFF00324A),
    background = Color(0xFF0F1D33),
    onBackground = Color.White,
    surface = DialogBg,
    onSurface = Color.White,
    surfaceVariant = Color(0x33FFFFFF),
    onSurfaceVariant = TextSoft,
    outline = Color(0x4DFFFFFF),
)

private fun TextStyle.glossy(): TextStyle = copy(shadow = TextShadow)

private val Base = Typography()

private val AppTypography = Typography(
    displayLarge = Base.displayLarge.copy(fontWeight = FontWeight.Thin, fontSize = 108.sp, lineHeight = 112.sp, letterSpacing = (-4).sp).glossy(),
    displayMedium = Base.displayMedium.copy(fontWeight = FontWeight.Light).glossy(),
    displaySmall = Base.displaySmall.copy(fontWeight = FontWeight.Light).glossy(),
    headlineLarge = Base.headlineLarge.copy(fontWeight = FontWeight.Normal).glossy(),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.Normal).glossy(),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.Medium).glossy(),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold).glossy(),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold).glossy(),
    titleSmall = Base.titleSmall.glossy(),
    bodyLarge = Base.bodyLarge.glossy(),
    bodyMedium = Base.bodyMedium.glossy(),
    bodySmall = Base.bodySmall.glossy(),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold).glossy(),
    labelMedium = Base.labelMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp).glossy(),
    labelSmall = Base.labelSmall.glossy(),
)

@Composable
fun ClimaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = AppTypography, content = content)
}
