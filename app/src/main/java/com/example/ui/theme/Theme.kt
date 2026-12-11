package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.audio.ThemeMode

private val WarmCreamScheme = lightColorScheme(
    primary = WarmCreamPrimary,
    onPrimary = Color.White,
    primaryContainer = WarmCreamPrimaryContainer,
    onPrimaryContainer = Color(0xFF4A2B0D),
    secondary = WarmCreamSecondary,
    onSecondary = Color.White,
    secondaryContainer = WarmCreamSecondaryContainer,
    onSecondaryContainer = Color(0xFF283521),
    tertiary = Color(0xFFC4826D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF7E2DB),
    onTertiaryContainer = Color(0xFF4D2316),
    background = WarmCreamBg,
    onBackground = WarmCreamInk,
    surface = WarmCreamSurface,
    onSurface = WarmCreamInk,
    surfaceVariant = WarmCreamSurfaceVariant,
    onSurfaceVariant = WarmCreamInkMuted,
    outline = WarmCreamOutline,
    outlineVariant = Color(0xFFE8E0D2)
)

private val MistSageScheme = lightColorScheme(
    primary = MistSagePrimary,
    onPrimary = Color.White,
    primaryContainer = MistSagePrimaryContainer,
    onPrimaryContainer = Color(0xFF143627),
    secondary = MistSageSecondary,
    onSecondary = Color.White,
    secondaryContainer = MistSageSecondaryContainer,
    onSecondaryContainer = Color(0xFF1E323C),
    tertiary = Color(0xFF7D9268),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE4ECD9),
    onTertiaryContainer = Color(0xFF2B381D),
    background = MistSageBg,
    onBackground = MistSageInk,
    surface = MistSageSurface,
    onSurface = MistSageInk,
    surfaceVariant = MistSageSurfaceVariant,
    onSurfaceVariant = MistSageInkMuted,
    outline = MistSageOutline,
    outlineVariant = Color(0xFFD7E4DA)
)

private val FrostBlueScheme = lightColorScheme(
    primary = FrostBluePrimary,
    onPrimary = Color.White,
    primaryContainer = FrostBluePrimaryContainer,
    onPrimaryContainer = Color(0xFF172C47),
    secondary = FrostBlueSecondary,
    onSecondary = Color.White,
    secondaryContainer = FrostBlueSecondaryContainer,
    onSecondaryContainer = Color(0xFF133838),
    tertiary = Color(0xFF7B7FB5),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE2E3F5),
    onTertiaryContainer = Color(0xFF26294F),
    background = FrostBlueBg,
    onBackground = FrostBlueInk,
    surface = FrostBlueSurface,
    onSurface = FrostBlueInk,
    surfaceVariant = FrostBlueSurfaceVariant,
    onSurfaceVariant = FrostBlueInkMuted,
    outline = FrostBlueOutline,
    outlineVariant = Color(0xFFD9E3EE)
)

private val TwilightSlateScheme = darkColorScheme(
    primary = TwilightPrimary,
    onPrimary = Color(0xFF151C3D),
    primaryContainer = TwilightPrimaryContainer,
    onPrimaryContainer = Color(0xFFDCE2FF),
    secondary = TwilightSecondary,
    onSecondary = Color(0xFF0E2B28),
    secondaryContainer = TwilightSecondaryContainer,
    onSecondaryContainer = Color(0xFFCBECE7),
    tertiary = Color(0xFFE8B4A0),
    onTertiary = Color(0xFF3A1F15),
    tertiaryContainer = Color(0xFF342625),
    onTertiaryContainer = Color(0xFFFCE2D8),
    background = TwilightBg,
    onBackground = TwilightInk,
    surface = TwilightSurface,
    onSurface = TwilightInk,
    surfaceVariant = TwilightSurfaceVariant,
    onSurfaceVariant = TwilightInkMuted,
    outline = TwilightOutline,
    outlineVariant = Color(0xFF292E3B)
)

private val NightBlackScheme = darkColorScheme(
    primary = NightLavender,
    onPrimary = Color(0xFF1D1736),
    primaryContainer = Color(0xFF232138),
    onPrimaryContainer = Color(0xFFEDE7F6),
    secondary = NightMint,
    onSecondary = Color(0xFF0A2E2B),
    secondaryContainer = Color(0xFF182D2B),
    onSecondaryContainer = Color(0xFFE0F2F1),
    tertiary = NightPeach,
    onTertiary = Color(0xFF3D1D14),
    tertiaryContainer = Color(0xFF2C1F28),
    onTertiaryContainer = Color(0xFFFCE4EC),
    background = PureBlackCanvas,
    onBackground = NightInk,
    surface = ObsidianSurface,
    onSurface = NightInk,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = NightInkMuted,
    outline = Color(0xFF2D3145),
    outlineVariant = Color(0xFF1E2130)
)

val SereneShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun SereneSpaceTheme(
    themeMode: ThemeMode = ThemeMode.WARM_CREAM,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ThemeMode.WARM_CREAM -> WarmCreamScheme
        ThemeMode.MIST_SAGE -> MistSageScheme
        ThemeMode.FROST_BLUE -> FrostBlueScheme
        ThemeMode.TWILIGHT_SLATE -> TwilightSlateScheme
        ThemeMode.NIGHT_BLACK -> NightBlackScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SereneTypography,
        shapes = SereneShapes,
        content = content
    )
}
