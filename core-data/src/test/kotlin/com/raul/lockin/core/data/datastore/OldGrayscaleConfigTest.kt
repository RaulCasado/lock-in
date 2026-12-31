package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ThemeMode
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class OldGrayscaleConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-old-grayscale").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        store = ConfigDataStore(dataStore, StoreHealth(), TestClock())
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `un config_json antiguo con el gris global se sigue leyendo sin perder lo demas`() = runTest {
        val old = """{"version":1,"settings":{"preset":"SOFT","themeMode":"DARK","grayscaleEnabled":true,""" +
            """"grayscaleStart":"21:00","grayscaleEnd":"07:00","notificationsEnabled":false},"plan":{},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val config = store.config.first()

        assertThat(config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(config.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(config.settings.notificationsEnabled).isFalse()
    }
}
