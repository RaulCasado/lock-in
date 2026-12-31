package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.BlockMode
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

class LegacyXConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var health: StoreHealth
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-legacy-x").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        health = StoreHealth()
        store = ConfigDataStore(dataStore, health, TestClock())
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `un ajuste guardado con X en SURFACE y X_VIDEO se lee con X entera y sin partes`() = runTest {
        val legacy = """{"version":1,"settings":{},"apps":[
            {"packageName":"com.twitter.android","label":"X","enabled":true,"pauseEnabled":false,
             "pauseSeconds":15,"dailyBudgetMinutes":20,"blockMode":"SURFACE",
             "fallbackBlockWholeApp":false,"disabledSurfaces":["X_VIDEO"]}
        ],"messages":[],"weeklyReviews":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = legacy }

        val config = store.config.first()
        val x = config.appConfigs.single { it.packageName == "com.twitter.android" }

        assertThat(x.blockMode).isEqualTo(BlockMode.WHOLE_APP)
        assertThat(x.fallbackBlockWholeApp).isTrue()
        assertThat(x.disabledSurfaces).isEmpty()
        assertThat(x.enabled).isTrue()
        assertThat(x.pauseEnabled).isFalse()
        assertThat(x.pauseSeconds).isEqualTo(15)
        assertThat(x.dailyBudgetMinutes).isEqualTo(20)
        assertThat(health.corruption.value).isFalse()
    }
}
