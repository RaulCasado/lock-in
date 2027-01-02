package com.raul.lockin.a11y.screen

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.R
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.model.pause.PauseReason
import java.time.Instant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class ModePauseCopyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `el modo cerrado explica el motivo y la hora si tiene fin`() {
        for ((phase, label) in listOf(
            ModePhase.BEFORE_SLEEP to "Antes de dormir",
            ModePhase.SLEEPING to "Estás durmiendo",
            ModePhase.FIRST_HOUR to "Primera hora",
            ModePhase.FOCUS to "Concentración",
        )) {
            val end = Instant.parse("2026-11-14T07:00:00Z")
            val request = request(PauseReason.MODE, phase, end)
            assertThat(pauseHeadline(context.resources, request)).isEqualTo("Ahora está cerrado.")
            assertThat(pauseDetail(context.resources, request)).isEqualTo("$label\nSe abre a las 08:00")
        }
    }

    @Test
    fun `sin hora de fin no promete cuando se abre`() {
        val request = request(PauseReason.MODE, ModePhase.SLEEPING, null)
        assertThat(pauseDetail(context.resources, request)).isEqualTo("Estás durmiendo")
        assertThat(context.getString(R.string.mode_wake_title)).isEqualTo("¿Te has despertado?")
    }

    @Test
    fun `la pregunta tiene su titulo y su texto`() {
        val request = OverlayRequest(
            packageName = "com.example",
            appLabel = "",
            surface = null,
            message = "",
            durationSec = 0,
            allowContinue = false,
            reason = PauseReason.MODE,
            kind = OverlayKind.WAKE_QUESTION,
        )
        assertThat(pauseHeadline(context.resources, request)).isEqualTo("¿Te has despertado?")
        assertThat(pauseDetail(context.resources, request))
            .isEqualTo("Han pasado más de 3 horas desde que te acostaste.")
    }

    @Test
    @Config(qualifiers = "en")
    fun `en ingles la frase de fabrica sale en ingles`() {
        val request = request(PauseReason.APP_OPEN, null, null).copy(message = "¿Para qué abres esto?")
        assertThat(pauseHeadline(context.resources, request)).isEqualTo("What are you opening this for?")
    }

    private fun request(reason: PauseReason, phase: ModePhase?, until: Instant?) = OverlayRequest(
        packageName = "com.example",
        appLabel = "App",
        surface = null,
        message = "",
        durationSec = 0,
        allowContinue = false,
        reason = reason,
        modePhase = phase,
        modeUntil = until,
        modeUntilLocal = until?.atZone(java.time.ZoneId.of("Europe/Madrid"))?.toLocalTime(),
    )
}
