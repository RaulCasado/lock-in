package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.HomeApps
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

class SwipeConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-swipe").toFile()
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
    fun `los gestos del inicio se guardan y se leen por separado`() = runTest {
        store.updateSettings { it.copy(swipeLeft = HomeApps.CAMERA, swipeRight = "com.example") }

        val settings = store.config.first().settings
        assertThat(settings.swipeLeft).isEqualTo(HomeApps.CAMERA)
        assertThat(settings.swipeRight).isEqualTo("com.example")

        store.updateSettings { it.copy(swipeLeft = null) }
        val cleared = store.config.first().settings
        assertThat(cleared.swipeLeft).isNull()
        assertThat(cleared.swipeRight).isEqualTo("com.example")
    }

    @Test
    fun `un archivo antiguo sin gestos del inicio se lee con nada en los dos lados`() = runTest {
        val old = """{"version":1,"settings":{"preset":"SOFT","homePackages":["com.example"]},"plan":{},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings
        assertThat(settings.homePackages).containsExactly("com.example")
        assertThat(settings.swipeLeft).isNull()
        assertThat(settings.swipeRight).isNull()
    }
}
