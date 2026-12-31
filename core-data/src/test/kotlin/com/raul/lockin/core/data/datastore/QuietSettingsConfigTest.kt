package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.repository.WantedConfig
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.SoundWho
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class QuietSettingsConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-quiet").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        clock = TestClock().apply { set(LocalDateTime.of(2026, 12, 30, 23, 0)) }
        store = ConfigDataStore(dataStore, StoreHealth(), clock)
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `lo elegido se guarda y se recupera sin espera`() = runTest {
        store.completeOnboarding(Preset.STRICT)

        store.updateSettings {
            it.copy(
                preset = Preset.SOFT,
                callsWho = SoundWho.ALL,
                messagesWho = SoundWho.NOBODY,
                repeatCallers = false,
                appAlertsEnabled = true,
                appAlertsPackages = listOf("com.example.chat"),
            )
        }

        val active = store.settings.first()
        assertThat(active.callsWho).isEqualTo(SoundWho.ALL)
        assertThat(active.messagesWho).isEqualTo(SoundWho.NOBODY)
        assertThat(active.repeatCallers).isFalse()
        assertThat(active.appAlertsEnabled).isTrue()
        assertThat(active.appAlertsPackages).containsExactly("com.example.chat")
        assertThat(active.preset).isEqualTo(Preset.STRICT)
        val wanted: WantedConfig = store.wanted.first()
        assertThat(wanted.startsAt).isNotNull()
        assertThat(wanted.config.settings.callsWho).isEqualTo(SoundWho.ALL)
    }

    @Test
    fun `una configuracion antigua sin estos campos usa los de fabrica`() = runTest {
        dataStore.edit { preferences ->
            preferences[StoreKeys.CONFIG_JSON] = """{"version":2,"settings":{"preset":"BALANCED"},"apps":[],"messages":[]}"""
        }

        val settings = store.settings.first()

        assertThat(settings.callsWho).isEqualTo(SoundWho.FAVORITES)
        assertThat(settings.messagesWho).isEqualTo(SoundWho.FAVORITES)
        assertThat(settings.repeatCallers).isTrue()
        assertThat(settings.appAlertsEnabled).isFalse()
        assertThat(settings.appAlertsPackages).isEmpty()
    }
}
