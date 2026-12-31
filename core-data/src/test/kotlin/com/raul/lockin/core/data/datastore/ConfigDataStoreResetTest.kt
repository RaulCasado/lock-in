package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.review.WeeklyReview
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

class ConfigDataStoreResetTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-reset").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        clock = TestClock()
        store = ConfigDataStore(dataStore, StoreHealth(), clock)
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `markReset borra las revisiones y conserva el resto de la configuracion y lo pendiente`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.saveWeeklyReview(review("2026-W46", "a"))
        store.saveWeeklyReview(review("2026-W47", "b"))
        store.updateSettings { it.copy(homePackages = listOf("com.inicio"), leisureBudgetMinutes = 180) }
        store.updateMessages { it + Message("custom", MessageTone.HARD, "Respira", isDefault = false) }
        store.updateAppConfigs { it + AppConfig(packageName = "com.example", label = "Example", pauseSeconds = 12) }
        store.setPreset(Preset.SOFT)

        store.markReset(Instant.parse("2026-11-14T08:05:00Z"))

        val active = store.config.first()
        assertThat(active.weeklyReviews).isEmpty()
        assertThat(active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(active.settings.homePackages).containsExactly("com.inicio")
        assertThat(active.settings.leisureBudgetMinutes).isEqualTo(180)
        assertThat(active.messages.map { it.id }).contains("custom")
        assertThat(active.appConfigs.single { it.packageName == "com.example" }.pauseSeconds).isEqualTo(12)
        val pending = store.wanted.first()
        assertThat(pending.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(pending.config.settings.preset).isEqualTo(Preset.SOFT)

        clock.advanceSeconds(24 * 60 * 60)
        val arrived = store.config.first()
        assertThat(arrived.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(arrived.weeklyReviews).isEmpty()
        assertThat(arrived.settings.homePackages).containsExactly("com.inicio")
        assertThat(arrived.messages.map { it.id }).contains("custom")
    }

    private fun review(isoWeek: String, achievement: String) = WeeklyReview(
        isoWeek = isoWeek,
        weekStart = LocalDate.of(2026, 11, 9),
        achievement = achievement,
        pattern = "pattern",
        experiment = "experiment",
        savedAt = Instant.parse("2026-11-14T20:00:00Z"),
    )
}
