package com.raul.lockin.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {

    @Test
    fun `todos los temas superan 4_5 de contraste`() {
        val cases = listOf(
            "oscuro/onBackground" to (DarkColors.onBackground to DarkColors.background),
            "oscuro/onSurfaceVariant" to (DarkColors.onSurfaceVariant to DarkColors.background),
            "oscuro/onPrimary" to (DarkColors.onPrimary to DarkColors.primary),
            "oscuro/error" to (DarkColors.error to DarkColors.background),
            "claro/onBackground" to (LightColors.onBackground to LightColors.background),
            "claro/onSurfaceVariant" to (LightColors.onSurfaceVariant to LightColors.background),
            "claro/onPrimary" to (LightColors.onPrimary to LightColors.primary),
            "claro/error" to (LightColors.error to LightColors.background),
        )

        cases.forEach { (name, colors) ->
            val (foreground, background) = colors
            val ratio = contrastRatio(foreground, background)
            assertTrue("$name: contraste $ratio por debajo de $MINIMUM_CONTRAST", ratio >= MINIMUM_CONTRAST)
        }
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val lighter = maxOf(relativeLuminance(foreground), relativeLuminance(background))
        val darker = minOf(relativeLuminance(foreground), relativeLuminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        val argb = color.toArgb()
        val red = linearChannel((argb shr 16) and 0xFF)
        val green = linearChannel((argb shr 8) and 0xFF)
        val blue = linearChannel(argb and 0xFF)
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    private fun linearChannel(channel: Int): Double {
        val value = channel / 255.0
        return if (value <= 0.04045) {
            value / 12.92
        } else {
            ((value + 0.055) / 1.055).pow(2.4)
        }
    }

    private companion object {
        const val MINIMUM_CONTRAST = 4.5
    }
}
