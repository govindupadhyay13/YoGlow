package yoglow.yogaassistant.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// YoGlow warm orange & cream identity paired with calm neutral measurement surfaces
val WarmCreamCanvas = Color(0xFFFDF3E9)
val SoftCreamSurface = Color(0xFFF5E8DA)
val WarmOrangePrimary = Color(0xFFD95D1E)
val SoftPeachContainer = Color(0xFFFCE2CE)
val WarmOchreSecondary = Color(0xFF8C5327)
val WarmSandContainer = Color(0xFFEDE0D1)
val EspressoInk = Color(0xFF281D18)
val WarmTaupe = Color(0xFF645349)
val CalmSageAccent = Color(0xFF2D6A4F)
val CalmAmber = Color(0xFF9C5B12)
val CalmAmberBg = Color(0xFFFAECD8)
val GentleCoral = Color(0xFFA2362B)
val GentleCoralBg = Color(0xFFF9E1DD)

private val YoGlowLightColorScheme = lightColorScheme(
    primary = WarmOrangePrimary,
    onPrimary = Color.White,
    primaryContainer = SoftPeachContainer,
    onPrimaryContainer = Color(0xFF4A1D06),
    secondary = WarmOchreSecondary,
    onSecondary = Color.White,
    secondaryContainer = WarmSandContainer,
    onSecondaryContainer = EspressoInk,
    background = WarmCreamCanvas,
    onBackground = EspressoInk,
    surface = WarmCreamCanvas,
    onSurface = EspressoInk,
    surfaceVariant = SoftCreamSurface,
    onSurfaceVariant = WarmTaupe,
    error = GentleCoral,
    onError = Color.White,
    errorContainer = GentleCoralBg,
    onErrorContainer = GentleCoral,
)

private val YoGlowTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun YogaAssistantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = YoGlowLightColorScheme,
        typography = YoGlowTypography,
        content = content,
    )
}
