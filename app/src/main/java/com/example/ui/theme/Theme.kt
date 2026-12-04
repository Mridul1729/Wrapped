package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val WhiteMoonColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    inversePrimary = LightInversePrimary,
)

private val BloodMoonColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    inversePrimary = DarkInversePrimary,
)

val PhasesShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Immutable
data class PhasesGlassTokens(
    val isDark: Boolean,
    val glassCard: Color,
    val glassNav: Color,
    val glassSubCard: Color,
    val glassBorder: Color,
    val specularTop: Color,
    val innerSheenTop: Color,
    val ambientOrbPrimary: Color,
    val ambientOrbSecondary: Color,
    val ambientOrbTertiary: Color,
    val templateAuraSurface: Color,
    val templateAuraTitle: Color,
    val templateAuraAccent: Color,
    val templateAuraSubtle: Color,
    val templateTelemetrySurface: Color,
)

private val WhiteMoonGlass = PhasesGlassTokens(
    isDark = false,
    glassCard = Color(0xDDFDF8F8),
    glassNav = Color(0xEEFFFFFF),
    glassSubCard = Color(0xD6FFF1F2),
    glassBorder = Color(0x99DFB5B9),
    specularTop = Color(0xEAFFFFFF),
    innerSheenTop = Color(0x66FFFFFF),
    ambientOrbPrimary = Color(0x3CD83B63),
    ambientOrbSecondary = Color(0x5257D6C9),
    ambientOrbTertiary = Color(0x3652B892),
    templateAuraSurface = Color(0xFF8C0D33),
    templateAuraTitle = Color(0xFFFFFFFF),
    templateAuraAccent = Color(0xFFFFC5CC),
    templateAuraSubtle = Color(0xFFFFE5E8),
    templateTelemetrySurface = Color(0xCC99EFE5),
)

private val BloodMoonGlass = PhasesGlassTokens(
    isDark = true,
    glassCard = DarkSurfaceContainer.copy(alpha = 0.72f),
    glassNav = DarkSurfaceContainer.copy(alpha = 0.88f),
    glassSubCard = DarkSurfaceContainerHigh.copy(alpha = 0.68f),
    glassBorder = DarkOutlineVariant.copy(alpha = 0.48f),
    specularTop = Color.White.copy(alpha = 0.24f),
    innerSheenTop = Color.White.copy(alpha = 0.12f),
    ambientOrbPrimary = DarkPrimaryContainer.copy(alpha = 0.38f),
    ambientOrbSecondary = DarkSecondaryContainer.copy(alpha = 0.32f),
    ambientOrbTertiary = DarkTertiaryContainer.copy(alpha = 0.26f),
    templateAuraSurface = DarkSurfaceContainerLowest,
    templateAuraTitle = DarkOnSurface,
    templateAuraAccent = DarkPrimary,
    templateAuraSubtle = DarkOnSurfaceVariant,
    templateTelemetrySurface = DarkSecondaryContainer.copy(alpha = 0.42f),
)

val LocalPhasesGlass = staticCompositionLocalOf { BloodMoonGlass }

@Composable
fun PhasesTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) BloodMoonColorScheme else WhiteMoonColorScheme
    val glassTokens = if (darkTheme) BloodMoonGlass else WhiteMoonGlass

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalPhasesGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PhasesTypography,
            shapes = PhasesShapes,
            content = content,
        )
    }
}
