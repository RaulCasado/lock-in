package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.ThemeMode
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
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

class LegacyLeisureConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-config-leisure").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(directory, "config.preferences_pb") })
        clock = TestClock()
        store = ConfigDataStore(dataStore, StoreHealth(), clock)
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    private suspend fun seedLegacyLeisure() {
        dataStore.edit { preferences ->
            preferences[CONFIG_JSON] = """{"version":1,"settings":{},"apps":[],"messages":[]}"""
        }
    }

    @Test
    fun `an app the user took out of leisure is not added back by the catalogue`() = runTest {
        seedLegacyLeisure()
        val day = clock.today()
        store.updateSettings {
            it.withLeisure("com.instagram.android", counts = false, today = day)
                .withLeisure("com.example", counts = true, today = day)
        }
        clock.advanceSeconds(24 * 60 * 60)

        val settings = store.config.first().settings
        assertThat(settings.leisurePackagesOn(clock.today())).doesNotContain("com.instagram.android")
        assertThat(settings.leisurePackagesOn(clock.today())).contains("com.example")
        assertThat(settings.leisurePackagesOn(day)).contains("com.instagram.android")
    }

    @Test
    fun `quitar ocio y volver a ponerlo manana cancela sin alterar dias pasados`() = runTest {
        seedLegacyLeisure()
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.updateSettings { it.withLeisure("com.instagram.android", counts = false, today = clock.today()) }
        assertThat(store.wanted.first().startsAt).isNotNull()

        clock.advanceSeconds(23 * 60 * 60)
        store.updateSettings { it.withLeisure("com.instagram.android", counts = true, today = clock.today()) }

        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isNull()
        assertThat(wanted.active.settings.leisurePackagesOn(LocalDate.of(2026, 11, 14)))
            .contains("com.instagram.android")
        assertThat(wanted.active.settings.leisureChanges).isEmpty()
    }

    @Test
    fun `el ocio quitado cuenta desde el dia que llega y no antes`() = runTest {
        seedLegacyLeisure()
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.updateSettings { it.withLeisure("com.instagram.android", counts = false, today = clock.today()) }
        clock.advanceSeconds(24 * 60 * 60)

        val settings = store.config.first().settings
        assertThat(settings.leisurePackagesOn(LocalDate.of(2026, 11, 14))).contains("com.instagram.android")
        assertThat(settings.leisurePackagesOn(LocalDate.of(2026, 11, 15)))
            .doesNotContain("com.instagram.android")
    }

    @Test
    fun `cambiar el tema al dia siguiente no mueve el plazo del ocio pendiente`() = runTest {
        seedLegacyLeisure()
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.updateSettings { it.withLeisure("com.instagram.android", counts = false, today = clock.today()) }
        assertThat(store.wanted.first().startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))

        clock.set(LocalDateTime.of(2026, 11, 15, 9, 0))
        store.updateSettings { it.copy(themeMode = ThemeMode.DARK) }

        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(wanted.active.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(wanted.config.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(wanted.config.settings.leisurePackagesOn(LocalDate.of(2026, 11, 15)))
            .doesNotContain("com.instagram.android")
    }

    @Test
    fun `quitar A quitar B y devolver A deja solo B con el plazo que toca`() = runTest {
        seedLegacyLeisure()
        val first = "com.instagram.android"
        val second = "com.twitter.android"
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.updateSettings { it.withLeisure(first, counts = false, today = clock.today()) }
        clock.set(LocalDateTime.of(2026, 11, 14, 12, 0))
        store.updateSettings { it.withLeisure(second, counts = false, today = clock.today()) }
        clock.set(LocalDateTime.of(2026, 11, 15, 10, 0))
        store.updateSettings { it.withLeisure(first, counts = true, today = clock.today()) }

        val pending = store.wanted.first()
        assertThat(pending.startsAt).isEqualTo(Instant.parse("2026-11-15T11:00:00Z"))
        val wantedLeisure = pending.config.settings.leisurePackagesOn(LocalDate.of(2026, 11, 15))
        assertThat(wantedLeisure).contains(first)
        assertThat(wantedLeisure).doesNotContain(second)

        clock.set(LocalDateTime.of(2026, 11, 15, 12, 0))
        val arrived = store.config.first().settings.leisurePackagesOn(LocalDate.of(2026, 11, 15))
        assertThat(arrived).contains(first)
        assertThat(arrived).doesNotContain(second)
    }
}
