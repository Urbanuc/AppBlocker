package com.lockdown.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object LockdownColors {
    val Background = Color(0xFF0E1015)
    val Surface = Color(0xFF171A21)
    val SurfaceHigh = Color(0xFF20242D)
    val Primary = Color(0xFF8B7CFF)
    val Unlock = Color(0xFF3DDC97)
    val Danger = Color(0xFFFF5D5D)
    val Warning = Color(0xFFFFB547)
    val Text = Color(0xFFEDEFF4)
    val TextMuted = Color(0xFF9AA0AE)
}

private val colors = darkColorScheme(
    primary = LockdownColors.Primary,
    onPrimary = Color(0xFF14102E),
    primaryContainer = Color(0xFF2B2550),
    onPrimaryContainer = Color(0xFFE3DEFF),
    secondary = LockdownColors.Unlock,
    onSecondary = Color(0xFF00281A),
    secondaryContainer = Color(0xFF123D2D),
    onSecondaryContainer = Color(0xFFBDF5DC),
    tertiary = LockdownColors.Warning,
    onTertiary = Color(0xFF2E1D00),
    background = LockdownColors.Background,
    onBackground = LockdownColors.Text,
    surface = LockdownColors.Background,
    onSurface = LockdownColors.Text,
    surfaceVariant = LockdownColors.SurfaceHigh,
    onSurfaceVariant = LockdownColors.TextMuted,
    surfaceContainerLowest = Color(0xFF0A0B0F),
    surfaceContainerLow = Color(0xFF13161C),
    surfaceContainer = LockdownColors.Surface,
    surfaceContainerHigh = LockdownColors.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF292E38),
    error = LockdownColors.Danger,
    onError = Color(0xFF2D0000),
    outline = Color(0xFF3A3F4B),
    outlineVariant = Color(0xFF2A2E37),
)

private val base = Typography()

private val typography = base.copy(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Bold),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
)

@Composable
fun LockdownTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
