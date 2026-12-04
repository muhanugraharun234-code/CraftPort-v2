package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldCore,
    onPrimary = Color(0xFF042619),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFF9DF7D0),
    secondary = ForgeAmber,
    onSecondary = Color(0xFF281800),
    secondaryContainer = ForgeAmberContainerDark,
    onSecondaryContainer = Color(0xFFFDE68A),
    tertiary = BlueprintCyan,
    onTertiary = Color(0xFF052436),
    tertiaryContainer = BlueprintContainerDark,
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = ObsidianBg,
    onBackground = TextOnDark,
    surface = ObsidianSurface,
    onSurface = TextOnDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextMutedOnDark,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F2C3B),
    error = RedstoneError,
    onError = Color(0xFF3F0B0E),
    errorContainer = RedstoneContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = ForgeAmberDeep,
    onSecondary = Color.White,
    secondaryContainer = ForgeAmberContainerLight,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = BlueprintCyanDeep,
    onTertiary = Color.White,
    tertiaryContainer = BlueprintContainerLight,
    onTertiaryContainer = Color(0xFF0C4A6E),
    background = ParchmentBg,
    onBackground = TextOnLight,
    surface = ParchmentSurface,
    onSurface = TextOnLight,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = TextMutedOnLight,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = ParchmentSurfaceVariant,
    surfaceContainerHigh = Color(0xFFDCE4EC),
    outline = ParchmentOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = RedstoneErrorDark,
    onError = Color.White,
    errorContainer = RedstoneContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val ModForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ModForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ModForgeTypography,
        shapes = ModForgeShapes,
        content = content
    )
}
