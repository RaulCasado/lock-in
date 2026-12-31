package com.raul.lockin.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun textStyle(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal): TextStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

internal val LockInTypography = Typography(
    displayLarge = textStyle(56, 60, FontWeight.Light),
    displayMedium = textStyle(44, 50, FontWeight.Light),
    displaySmall = textStyle(36, 42, FontWeight.Light),
    headlineLarge = textStyle(32, 38, FontWeight.Light),
    headlineMedium = textStyle(26, 32, FontWeight.Light),
    headlineSmall = textStyle(22, 28, FontWeight.Light),
    titleLarge = textStyle(22, 28, FontWeight.Light),
    titleMedium = textStyle(18, 26),
    titleSmall = textStyle(16, 22),
    bodyLarge = textStyle(16, 24),
    bodyMedium = textStyle(15, 22),
    bodySmall = textStyle(14, 20),
    labelLarge = textStyle(14, 20),
    labelMedium = textStyle(13, 18),
    labelSmall = textStyle(12, 16),
)
