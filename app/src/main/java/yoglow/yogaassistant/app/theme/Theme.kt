package yoglow.yogaassistant.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val WarmOffWhite = Color(0xFFF7F5F0)
val SoftCreamSurface = Color(0xFFEEEAE0)
val DeepForest = Color(0xFF1B4332)
val MutedSage = Color(0xFF52796F)
val SoftSageContainer = Color(0xFFD8E6DF)
val WarmSand = Color(0xFFE6DEC8)
val CharcoalInk = Color(0xFF1C2420)
val MutedSlate = Color(0xFF4F5D55)
val CalmAmber = Color(0xFF9C6615)
val CalmAmberBg = Color(0xFFF9EED7)
val GentleCoral = Color(0xFF9E3A2F)
val GentleCoralBg = Color(0xFFF8E2DF)

private val YogaLightColorScheme = lightColorScheme(
    primary = DeepForest,
    onPrimary = Color.White,
    primaryContainer = SoftSageContainer,
    onPrimaryContainer = DeepForest,
    secondary = MutedSage,
    onSecondary = Color.White,
    secondaryContainer = WarmSand,
    onSecondaryContainer = CharcoalInk,
    background = WarmOffWhite,
    onBackground = CharcoalInk,
    surface = WarmOffWhite,
    onSurface = CharcoalInk,
    surfaceVariant = SoftCreamSurface,
    onSurfaceVariant = MutedSlate,
    error = GentleCoral,
    onError = Color.White,
    errorContainer = GentleCoralBg,
    onErrorContainer = GentleCoral,
)

private val YogaTypography = Typography(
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
        colorScheme = YogaLightColorScheme,
        typography = YogaTypography,
        content = content,
    )
}
