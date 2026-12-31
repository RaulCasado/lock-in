package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.plan.DailyGoals
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class ReminderHoursConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-config-reminders").toFile()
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

    @Test
    fun `version 1 con avisos apagados deja los dos apagados`() = runTest {
        val old = """{"version":1,"settings":{"notificationsEnabled":false},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings

        assertThat(settings.dailyReminderEnabled).isFalse()
        assertThat(settings.weeklyReminderEnabled).isFalse()
        assertThat(settings.dailyReminderTime).isEqualTo(LocalTime.of(22, 0))
        assertThat(settings.weeklyReminderTime).isEqualTo(LocalTime.of(17, 0))
    }

    @Test
    fun `version 2 sin campos nuevos y avisos apagados deja los dos apagados`() = runTest {
        val old = """{"version":2,"settings":{"notificationsEnabled":false,"themeMode":"DARK"},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings

        assertThat(settings.dailyReminderEnabled).isFalse()
        assertThat(settings.weeklyReminderEnabled).isFalse()
    }

    @Test
    fun `version 2 sin campos nuevos y avisos encendidos enciende los dos`() = runTest {
        val old = """{"version":2,"settings":{"notificationsEnabled":true},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings

        assertThat(settings.dailyReminderEnabled).isTrue()
        assertThat(settings.weeklyReminderEnabled).isTrue()
        assertThat(settings.weeklyReminderDay).isEqualTo(DayOfWeek.SUNDAY)
    }

    @Test
    fun `los avisos independientes se guardan y se leen enteros`() = runTest {
        dataStore.edit { preferences ->
            preferences[CONFIG_JSON] = """{"version":2,"settings":{"notificationsEnabled":true,""" +
                """"dailyReminderEnabled":false,"dailyReminderTime":"06:30","weeklyReminderEnabled":true,""" +
                """"weeklyReminderDay":"MONDAY","weeklyReminderTime":"09:00"},"apps":[],"messages":[]}"""
        }

        val read = store.config.first().settings
        assertThat(read.dailyReminderEnabled).isFalse()
        assertThat(read.dailyReminderTime).isEqualTo(LocalTime.of(6, 30))
        assertThat(read.weeklyReminderEnabled).isTrue()
        assertThat(read.weeklyReminderDay).isEqualTo(DayOfWeek.MONDAY)
        assertThat(read.weeklyReminderTime).isEqualTo(LocalTime.of(9, 0))

        store.updateSettings {
            it.copy(
                dailyReminderEnabled = true,
                dailyReminderTime = LocalTime.of(23, 0),
                weeklyReminderDay = DayOfWeek.WEDNESDAY,
                weeklyReminderTime = LocalTime.of(8, 0),
            )
        }
        val saved = store.config.first().settings
        assertThat(saved.dailyReminderEnabled).isTrue()
        assertThat(saved.dailyReminderTime).isEqualTo(LocalTime.of(23, 0))
        assertThat(saved.weeklyReminderDay).isEqualTo(DayOfWeek.WEDNESDAY)
        assertThat(saved.weeklyReminderTime).isEqualTo(LocalTime.of(8, 0))
    }

    @Test
    fun `cambiar tus horas vale al momento sin tocar las metas ni mover lo pendiente`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(60 * 60)
        val goals = DailyGoals(screenMinutesMax = 180, blocksMin = 2)
        store.updateSettings {
            it.copy(
                goals = goals,
                preSleepWindowStart = LocalTime.of(8, 0),
                preSleepWindowEnd = LocalTime.of(16, 0),
                screenFreeStartHour = 10,
                screenFreeEndHour = 22,
            )
        }

        val wanted = store.wanted.first()
        assertThat(wanted.active.settings.goals).isEqualTo(goals)
        assertThat(wanted.active.settings.preSleepWindowStart).isEqualTo(LocalTime.of(8, 0))
        assertThat(wanted.active.settings.preSleepWindowEnd).isEqualTo(LocalTime.of(16, 0))
        assertThat(wanted.active.settings.screenFreeStartHour).isEqualTo(10)
        assertThat(wanted.active.settings.screenFreeEndHour).isEqualTo(22)
        assertThat(wanted.config.settings.goals).isEqualTo(goals)
        assertThat(wanted.config.settings.preSleepWindowStart).isEqualTo(LocalTime.of(8, 0))
        assertThat(wanted.config.settings.screenFreeEndHour).isEqualTo(22)
        assertThat(wanted.startsAt).isNotNull()

        clock.advanceSeconds(23 * 60 * 60)
        val arrived = store.config.first().settings
        assertThat(arrived.preset).isEqualTo(Preset.SOFT)
        assertThat(arrived.goals).isEqualTo(goals)
        assertThat(arrived.preSleepWindowStart).isEqualTo(LocalTime.of(8, 0))
        assertThat(arrived.preSleepWindowEnd).isEqualTo(LocalTime.of(16, 0))
        assertThat(arrived.screenFreeStartHour).isEqualTo(10)
        assertThat(arrived.screenFreeEndHour).isEqualTo(22)
    }
}
