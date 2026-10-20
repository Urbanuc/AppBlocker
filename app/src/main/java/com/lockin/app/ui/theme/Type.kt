package com.lockin.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lockin.app.R

/** Newsreader (SIL OFL), cut at three static weights: thin for big numbers, light/regular for titles. */
val Serif = FontFamily(
    Font(R.font.serif_thin, FontWeight.ExtraLight),
    Font(R.font.serif_light, FontWeight.Light),
    Font(R.font.serif_regular, FontWeight.Normal),
)

/** Giant counting-up timer. Tabular figures keep the digits from jittering every second. */
val TimerStyle = TextStyle(
    fontFamily = Serif,
    fontWeight = FontWeight.ExtraLight,
    fontSize = 88.sp,
    lineHeight = 92.sp,
    letterSpacing = (-1).sp,
    fontFeatureSettings = "tnum",
)

val BigNumberStyle = TextStyle(
    fontFamily = Serif,
    fontWeight = FontWeight.Light,
    fontSize = 44.sp,
    lineHeight = 48.sp,
    fontFeatureSettings = "tnum",
)

val LockInTypography = Typography(
    displayLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.ExtraLight, fontSize = 96.sp, lineHeight = 100.sp, letterSpacing = (-2).sp),
    displayMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.ExtraLight, fontSize = 64.sp, lineHeight = 68.sp, letterSpacing = (-1).sp),
    displaySmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Light, fontSize = 44.sp, lineHeight = 48.sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Light, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Light, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.4.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp),
)
