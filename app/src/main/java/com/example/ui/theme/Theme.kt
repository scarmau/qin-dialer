package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = OnSignalEmerald,
    primaryContainer = SignalEmeraldContainer,
    onPrimaryContainer = OnSignalEmeraldContainer,
    secondary = FocusAmber,
    onSecondary = OnFocusAmber,
    secondaryContainer = FocusAmberContainer,
    onSecondaryContainer = FocusAmber,
    tertiary = SlateCyan,
    onTertiary = ObsidianBg,
    tertiaryContainer = SlateCyanContainer,
    onTertiaryContainer = SlateCyan,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = AlertCoral,
    onError = OnAlertCoral,
    errorContainer = AlertCoralContainer,
    onErrorContainer = AlertCoral,
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightSurface,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = FocusAmber,
    onSecondary = OnFocusAmber,
    secondaryContainer = FocusAmberContainer,
    onSecondaryContainer = FocusAmber,
    tertiary = SlateCyan,
    onTertiary = TextPrimaryLight,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurfaceHigh,
    surfaceContainerHigh = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightSurfaceHighest,
    error = AlertCoral,
    onError = LightSurface,
)

private val QinShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun QinDialerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Default to high-contrast dark theme ideal for compact Qin F25 screens;
    // supports light theme if explicitly requested.
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = QinShapes,
        content = content,
    )
}
