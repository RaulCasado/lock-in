package com.raul.lockin.core.model.config

import com.google.common.truth.Truth.assertThat
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Test

class ReminderSettingsTest {

    @Test
    fun `por defecto los dos avisos estan encendidos a sus horas`() {
        val settings = AppSettings()

        assertThat(settings.dailyReminderEnabled).isTrue()
        assertThat(settings.dailyReminderTime).isEqualTo(LocalTime.of(22, 0))
        assertThat(settings.weeklyReminderEnabled).isTrue()
        assertThat(settings.weeklyReminderDay).isEqualTo(DayOfWeek.SUNDAY)
        assertThat(settings.weeklyReminderTime).isEqualTo(LocalTime.of(17, 0))
    }

    @Test
    fun `la noche no puede empezar y terminar a la misma hora`() {
        val valid = AppSettings(preSleepWindowStart = LocalTime.of(23, 0), preSleepWindowEnd = LocalTime.of(0, 0))
        assertThat(valid.preSleepWindowStart.hour).isEqualTo(23)
        assertThat(valid.preSleepWindowEnd.hour).isEqualTo(0)
        assertThrows { AppSettings(preSleepWindowStart = LocalTime.of(8, 0), preSleepWindowEnd = LocalTime.of(8, 0)) }
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            assertThat(expected).isNotNull()
        }
    }
}
