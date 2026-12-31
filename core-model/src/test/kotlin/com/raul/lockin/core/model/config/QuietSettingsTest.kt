package com.raul.lockin.core.model.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class QuietSettingsTest {

    @Test
    fun `de fabrica favoritos, dos llamadas suenan y app por app apagado`() {
        val settings = AppSettings()

        assertThat(settings.callsWho).isEqualTo(SoundWho.FAVORITES)
        assertThat(settings.messagesWho).isEqualTo(SoundWho.FAVORITES)
        assertThat(settings.repeatCallers).isTrue()
        assertThat(settings.appAlertsEnabled).isFalse()
        assertThat(settings.appAlertsPackages).isEmpty()
        assertThat(SoundWho.entries).containsExactly(
            SoundWho.NOBODY,
            SoundWho.FAVORITES,
            SoundWho.CONTACTS,
            SoundWho.ALL,
        ).inOrder()
    }
}
