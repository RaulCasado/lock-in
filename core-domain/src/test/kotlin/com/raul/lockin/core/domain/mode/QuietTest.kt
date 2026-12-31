package com.raul.lockin.core.domain.mode

import com.google.common.truth.Truth.assertThat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Test

class QuietTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val night = Instant.parse("2026-12-30T22:00:00Z")

    @Test
    fun `solo callan durmiendo y concentrado`() {
        val before = ModeState().startBeforeSleep(night, 30)
        assertThat(before.shouldSilence(night)).isFalse()
        assertThat(before.shouldSilence(night.plus(Duration.ofMinutes(30)))).isTrue()

        val sleeping = ModeState().startBeforeSleep(night, 0)
        assertThat(sleeping.shouldSilence(night)).isTrue()
        assertThat(sleeping.shouldSilence(night.plus(Duration.ofHours(16)))).isFalse()

        val firstHour = ModeState().startBeforeSleep(night, 0).wake(night.plus(Duration.ofHours(8)), zone, 60)
        assertThat(firstHour.shouldSilence(night.plus(Duration.ofHours(8)))).isFalse()
        assertThat(firstHour.shouldSilence(night.plus(Duration.ofHours(8)).plus(Duration.ofMinutes(30)))).isFalse()

        val focus = ModeState().startFocus(night, 50)
        assertThat(focus.shouldSilence(night)).isTrue()
        assertThat(focus.shouldSilence(night.plus(Duration.ofMinutes(49)))).isTrue()
        assertThat(focus.shouldSilence(night.plus(Duration.ofMinutes(50)))).isFalse()

        val endless = ModeState().startFocus(night, 0)
        assertThat(endless.shouldSilence(night.plus(Duration.ofDays(40)))).isTrue()
        assertThat(ModeState().shouldSilence(night)).isFalse()
        assertThat(ModeState().startBeforeSleep(night, 0).stopEarly(night, zone).shouldSilence(night)).isFalse()
    }

    @Test
    fun `el siguiente cambio avisa cuando empieza o termina de callar`() {
        val before = ModeState().startBeforeSleep(night, 30)
        assertThat(before.nextChange(night)).isEqualTo(night.plus(Duration.ofMinutes(30)))

        val sleeping = ModeState().startBeforeSleep(night, 0)
        val sleepingStart = night
        assertThat(sleeping.nextChange(night)).isEqualTo(sleepingStart.plus(Duration.ofHours(16)))

        val firstHour = sleeping.wake(night.plus(Duration.ofHours(8)), zone, 60)
        assertThat(firstHour.nextChange(night.plus(Duration.ofHours(8)))).isEqualTo(night.plus(Duration.ofHours(9)))

        val focus = ModeState().startFocus(night, 50)
        assertThat(focus.nextChange(night)).isEqualTo(night.plus(Duration.ofMinutes(50)))
        assertThat(focus.nextChange(night.plus(Duration.ofMinutes(50)))).isNull()
        assertThat(ModeState().startFocus(night, 0).nextChange(night)).isNull()
        assertThat(ModeState().nextChange(night)).isNull()
        assertThat(firstHour.nextChange(night.plus(Duration.ofHours(9)))).isNull()
    }
}
