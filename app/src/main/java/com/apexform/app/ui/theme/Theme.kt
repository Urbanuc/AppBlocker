package com.apexform.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** The whole palette: near-black surfaces, grey text and one electric-blue accent. */
object ApexColors {
    val Background = Color(0xFF07080B)
    val Card = Color(0xFF12151B)
    val CardHigh = Color(0xFF1B1F28)
    val Outline = Color(0xFF2A2F3B)
    val Accent = Color(0xFF2E7BFF)
    val AccentDim = Color(0xFF12284F)
    val Text = Color(0xFFF3F5F9)
    val TextDim = Color(0xFF939CAC)
    val TextFaint = Color(0xFF5B6372)
    val Danger = Color(0xFFFF6B78)
}

private val scheme = darkColorScheme(
    primary = ApexColors.Accent,
    onPrimary = Color.White,
    primaryContainer = ApexColors.AccentDim,
    onPrimaryContainer = Color(0xFFD9E6FF),
    secondary = ApexColors.Accent,
    onSecondary = Color.White,
    secondaryContainer = ApexColors.AccentDim,
    onSecondaryContainer = Color(0xFFD9E6FF),
    tertiary = ApexColors.Accent,
    onTertiary = Color.White,
    background = ApexColors.Background,
    onBackground = ApexColors.Text,
    surface = ApexColors.Background,
    onSurface = ApexColors.Text,
    surfaceVariant = ApexColors.CardHigh,
    onSurfaceVariant = ApexColors.TextDim,
    surfaceContainerLowest = ApexColors.Background,
    surfaceContainerLow = ApexColors.Card,
    surfaceContainer = ApexColors.Card,
    surfaceContainerHigh = ApexColors.CardHigh,
    surfaceContainerHighest = ApexColors.CardHigh,
    outline = ApexColors.Outline,
    outlineVariant = ApexColors.Outline,
    error = ApexColors.Danger,
    onError = Color.Black,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Dark theme only, by design. */
@Composable
fun ApexTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}
