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
import com.raul.lockin.core.model.plan.DailyGoals
import java.io.File
import java.nio.file.Files
import java.time.Instant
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

class ConfigGoalsTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var health: StoreHealth
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-config").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        health = StoreHealth()
        clock = TestClock()
        store = ConfigDataStore(dataStore, health, clock)
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `un archivo antiguo sin metas se lee sin metas y conserva todo lo demas`() = runTest {
        val old = """{"version":1,"settings":{"preset":"SOFT","themeMode":"DARK","firstHourMinutes":90,""" +
            """"leisureBudgetMinutes":180},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings

        assertThat(settings.goals).isEqualTo(DailyGoals())
        assertThat(settings.preset).isEqualTo(Preset.SOFT)
        assertThat(settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(settings.firstHourMinutes).isEqualTo(90)
        assertThat(settings.leisureBudgetMinutes).isEqualTo(180)
        assertThat(health.corruption.value).isFalse()
    }

    @Test
    fun `una meta fuera de rango se lee como null sin tirar el resto de ajustes`() = runTest {
        val old = """{"version":1,"settings":{"themeMode":"DARK","firstHourMinutes":90,"leisureBudgetMinutes":180,""" +
            """"goals":{"screenMinutesMax":-5,"unlocksMax":60,"firstHourMinutesMax":999,""" +
            """"preSleepMinutesMax":10,"blocksMin":0}},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings

        assertThat(settings.goals).isEqualTo(
            DailyGoals(
                screenMinutesMax = null,
                unlocksMax = 60,
                firstHourMinutesMax = null,
                preSleepMinutesMax = 10,
                blocksMin = null,
            ),
        )
        assertThat(settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(settings.firstHourMinutes).isEqualTo(90)
        assertThat(settings.leisureBudgetMinutes).isEqualTo(180)
        assertThat(health.corruption.value).isFalse()
    }

    @Test
    fun `las metas se guardan y se leen enteras`() = runTest {
        val goals = DailyGoals(300, 80, 0, 15, 2)
        store.updateSettings { it.copy(goals = goals) }

        assertThat(store.config.first().settings.goals).isEqualTo(goals)
    }

    @Test
    fun `cambiar meta y duraciones vale al momento sin perder ni adelantar lo pendiente`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(60 * 60)
        val desired = DailyGoals(screenMinutesMax = 240, firstHourMinutesMax = 30, blocksMin = 3)
        store.updateSettings {
            it.copy(
                goals = desired,
                firstHourMinutes = 30,
                preSleepBufferMinutes = 60,
                screenFreeBlockMinutes = 30,
            )
        }

        val wanted = store.wanted.first()
        assertThat(wanted.active.settings.goals).isEqualTo(desired)
        assertThat(wanted.active.settings.firstHourMinutes).isEqualTo(30)
        assertThat(wanted.active.settings.preSleepBufferMinutes).isEqualTo(60)
        assertThat(wanted.active.settings.screenFreeBlockMinutes).isEqualTo(30)
        assertThat(wanted.active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(wanted.config.settings.goals).isEqualTo(desired)
        assertThat(wanted.config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))

        clock.advanceSeconds(23 * 60 * 60)
        val arrived = store.config.first().settings
        assertThat(arrived.preset).isEqualTo(Preset.SOFT)
        assertThat(arrived.goals).isEqualTo(desired)
        assertThat(arrived.firstHourMinutes).isEqualTo(30)
        assertThat(arrived.preSleepBufferMinutes).isEqualTo(60)
        assertThat(arrived.screenFreeBlockMinutes).isEqualTo(30)
    }
}
