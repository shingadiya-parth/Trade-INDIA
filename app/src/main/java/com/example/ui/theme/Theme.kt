package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val InstitutionalDarkScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricBlue,
    onSecondary = TextPrimary,
    secondaryContainer = NavySurfaceHighest,
    onSecondaryContainer = TextPrimary,
    tertiary = SignalCall,
    onTertiary = ObsidianBg,
    tertiaryContainer = SignalCallContainer,
    onTertiaryContainer = SignalCall,
    error = SignalPut,
    onError = Color.White,
    errorContainer = SignalPutContainer,
    onErrorContainer = SignalPut,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = NavyDeep,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = NavyDeep,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceHigh,
    surfaceContainerHighest = NavySurfaceHighest,
    outline = GlassBorder,
    outlineVariant = DividerSubtle,
)

private val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun TradeIntelligenceTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = InstitutionalDarkScheme,
        typography = TerminalTypography,
        shapes = TerminalShapes,
        content = content,
    )
}
