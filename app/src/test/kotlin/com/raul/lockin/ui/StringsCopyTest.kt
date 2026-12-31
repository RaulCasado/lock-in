package com.raul.lockin.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.ui.settings.SettingsSection
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StringsCopyTest {

    @Test
    @Config(qualifiers = "es")
    fun `borrar mediciones nombra las revisiones`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(context.getString(R.string.settings_delete_body)).contains("revisiones")
    }

    @Test
    @Config(qualifiers = "en")
    fun `delete measurements names the weekly reviews`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(context.getString(R.string.settings_delete_body)).contains("reviews")
    }

    @Test
    @Config(qualifiers = "es")
    fun `los textos de hora automatica nombran la zona horaria`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(context.getString(R.string.settings_when_automatic)).contains("zona")
        assertThat(context.getString(com.raul.lockin.a11y.R.string.scroll_closed_auto_time)).contains("zona")
    }

    @Test
    @Config(qualifiers = "en")
    fun `automatic time texts name the time zone`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(context.getString(R.string.settings_when_automatic)).contains("time zone")
        assertThat(context.getString(com.raul.lockin.a11y.R.string.scroll_closed_auto_time)).contains("time zone")
    }

    @Test
    @Config(qualifiers = "es")
    fun `el aviso de fondo manda a una seccion real de ajustes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reason = context.getString(com.raul.lockin.monitor.R.string.monitor_reason_overlay)
        val section = reason.substringAfter("Ajustes → ").substringBefore('.').trim()

        assertThat(SettingsSection.entries.map { context.getString(it.titleRes) }).contains(section)
        assertThat(reason.lowercase()).doesNotContain("overlay")
    }

    @Test
    @Config(qualifiers = "en")
    fun `the overlay warning points to a real settings section`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reason = context.getString(com.raul.lockin.monitor.R.string.monitor_reason_overlay)
        val section = reason.substringAfter("Settings → ").substringBefore('.').trim()

        assertThat(SettingsSection.entries.map { context.getString(it.titleRes) }).contains(section)
        assertThat(reason.lowercase()).doesNotContain("overlay")
    }

    @Test
    @Config(qualifiers = "es")
    fun `ocio avisa de las 24 horas para desmarcar`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val note = context.getString(R.string.settings_app_leisure_note)

        assertThat(note).contains("desde hoy")
        assertThat(note).contains("24 horas")
    }

    @Test
    @Config(qualifiers = "en")
    fun `leisure warns that unmarking takes 24 hours`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val note = context.getString(R.string.settings_app_leisure_note)

        assertThat(note).contains("24 hours")
    }

    @Test
    @Config(qualifiers = "es")
    fun `las pausas vacias hablan de los ultimos 7 dias`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertThat(context.getString(R.string.progress_pauses_empty)).contains("7 días")
    }

    @Test
    @Config(qualifiers = "en")
    fun `empty pauses talk about the last 7 days`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertThat(context.getString(R.string.progress_pauses_empty)).contains("7 days")
    }
}
