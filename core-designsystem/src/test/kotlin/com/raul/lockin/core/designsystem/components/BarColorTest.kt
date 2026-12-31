package com.raul.lockin.core.designsystem.components

import com.raul.lockin.core.designsystem.theme.DarkColors
import com.raul.lockin.core.designsystem.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BarColorTest {

    @Test
    fun `un día sin datos no se pinta como un día con uso`() {
        listOf(DarkColors, LightColors).forEach {
            assertNotEquals(it.barColor(hasData = true), it.barColor(hasData = false))
        }
    }

    @Test
    fun `hoy se pinta atenuado y no como los días con uso o sin datos`() {
        listOf(DarkColors, LightColors).forEach {
            val today = it.barColor(hasData = true, isToday = true)
            assertNotEquals(it.barColor(hasData = true), today)
            assertNotEquals(it.barColor(hasData = false), today)
            assertEquals(it.barColor(hasData = false), it.barColor(hasData = false, isToday = true))
        }
    }
}
