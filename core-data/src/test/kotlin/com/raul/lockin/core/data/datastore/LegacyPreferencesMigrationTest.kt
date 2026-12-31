package com.raul.lockin.core.data.datastore

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.Preset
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyPreferencesMigrationTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-migration").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `stage one shared preferences are migrated`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("lockin_onboarding", Context.MODE_PRIVATE).edit {
            putBoolean("onboarding_done", true)
            putString("onboarding_preset", Preset.SOFT.name)
        }

        val dataStore = PreferenceDataStoreFactory.create(
            migrations = listOf(SharedPreferencesMigration(context, "lockin_onboarding")),
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        val store = ConfigDataStore(dataStore, StoreHealth(), TestClock())

        val config = store.config.first()
        assertThat(config.onboardingDone).isTrue()
        assertThat(config.settings.preset).isEqualTo(Preset.SOFT)
    }
}
