package com.raul.lockin.data

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.domain.scroll.ScrollStatus
import com.raul.lockin.core.domain.scroll.add
import com.raul.lockin.core.domain.scroll.status
import com.raul.lockin.core.model.config.ScrollClosure
import java.time.Duration
import java.time.Instant
import java.util.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidClockTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val clock = AndroidClock(context)

    @Test
    fun `la hora solo es automatica con hora y zona automaticas`() {
        set(autoTime = 1, autoTimeZone = 1)
        assertThat(clock.isAutomatic()).isTrue()

        set(autoTime = 1, autoTimeZone = 0)
        assertThat(clock.isAutomatic()).isFalse()

        set(autoTime = 0, autoTimeZone = 1)
        assertThat(clock.isAutomatic()).isFalse()

        set(autoTime = 0, autoTimeZone = 0)
        assertThat(clock.isAutomatic()).isFalse()
    }

    @Test
    fun `con la zona manual el scroll queda cerrado y al volver a automatica conserva el estado`() {
        val previousZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
            val start = Instant.parse("2026-12-27T09:00:00Z")
            val end = start.plusSeconds(4 * 60)
            set(autoTime = 1, autoTimeZone = 1)
            val scroll = ScrollClosure(enabled = true)
            val before = ScrollState().add(start, end, clock, scroll)
            assertThat(before.spent).isEqualTo(Duration.ofMinutes(4))

            set(autoTime = 1, autoTimeZone = 0)
            val closed = before.add(end, end.plusSeconds(4 * 60), clock, scroll)
            assertThat(closed).isEqualTo(before)
            assertThat(closed.status(end, clock, scroll)).isEqualTo(ScrollStatus.AutomaticTimeOff)

            set(autoTime = 1, autoTimeZone = 1)
            assertThat(closed.status(end, clock, scroll)).isEqualTo(ScrollStatus.Open(Duration.ofMinutes(6)))
        } finally {
            TimeZone.setDefault(previousZone)
        }
    }

    private fun set(autoTime: Int, autoTimeZone: Int) {
        Settings.Global.putInt(context.contentResolver, Settings.Global.AUTO_TIME, autoTime)
        Settings.Global.putInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, autoTimeZone)
    }
}
