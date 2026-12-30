package com.citywalk.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CitywalkLightColorScheme = lightColorScheme(
    primary = Moss,
    onPrimary = PureWhite,
    primaryContainer = MatchaSoft,
    onPrimaryContainer = MossDark,
    secondary = Moss,
    onSecondary = PureWhite,
    secondaryContainer = SurfaceWarmCard,
    onSecondaryContainer = Ink,
    tertiary = MapRiverLabel,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = Ink,
    surface = PureWhite,
    onSurface = Ink,
    surfaceVariant = SurfaceSoft,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = WarmWhite,
    surfaceContainer = SurfaceSoft,
    surfaceContainerHigh = MatchaSoft,
    surfaceContainerHighest = HairlineStrong,
    outline = HairlineStrong,
    outlineVariant = Hairline,
    error = DangerInk,
    onError = PureWhite,
    errorContainer = DangerSoft,
    onErrorContainer = DangerInk,
)

private val CitywalkShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun CitywalkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CitywalkLightColorScheme,
        typography = CitywalkTypography,
        shapes = CitywalkShapes,
        content = content,
    )
}
