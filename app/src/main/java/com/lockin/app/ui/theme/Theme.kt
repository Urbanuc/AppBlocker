package com.lockin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LockInColors = darkColorScheme(
    primary = Gold,
    onPrimary = Ink,
    primaryContainer = GoldDeep,
    onPrimaryContainer = GoldBright,
    secondary = Gold,
    onSecondary = Ink,
    secondaryContainer = GoldDeep,
    onSecondaryContainer = GoldBright,
    tertiary = GoldBright,
    onTertiary = Ink,
    background = Ink,
    onBackground = Bone,
    surface = Ink,
    onSurface = Bone,
    surfaceVariant = Surface2,
    onSurfaceVariant = Mist,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface3,
    outline = Mist,
    outlineVariant = Hairline,
    error = Danger,
    onError = Ink,
)

@Composable
fun LockInTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LockInColors,
        typography = LockInTypography,
        content = content,
    )
}
