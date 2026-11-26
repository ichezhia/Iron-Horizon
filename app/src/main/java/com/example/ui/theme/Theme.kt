package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val IronHorizonColorScheme = darkColorScheme(
    primary = TacticalAmber,
    onPrimary = GunmetalDeep,
    primaryContainer = TacticalAmberDark,
    onPrimaryContainer = SandText,
    secondary = OliveArmor,
    onSecondary = SandText,
    secondaryContainer = OliveDark,
    onSecondaryContainer = SandText,
    tertiary = SteelBlue,
    onTertiary = GunmetalDeep,
    background = GunmetalDeep,
    onBackground = SandText,
    surface = GunmetalSurface,
    onSurface = SandText,
    surfaceVariant = GunmetalCard,
    onSurfaceVariant = MutedSteelText,
    outline = GunmetalBorder,
    error = CrimsonAlert,
    onError = SandText
)

@Composable
fun IronHorizonTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IronHorizonColorScheme,
        typography = IronHorizonTypography,
        content = content
    )
}
