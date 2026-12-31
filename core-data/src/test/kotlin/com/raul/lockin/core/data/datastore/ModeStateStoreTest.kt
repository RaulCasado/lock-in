package com.raul.lockin.core.data.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.repository.ScrollStateDataStore
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.NightRecord
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ModeStateStoreTest {

    private val file: File =
        File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "mode-test-${System.nanoTime()}.preferences_pb")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
    private val clock = TestClock(instant = Instant.parse("2026-12-30T22:00:00Z"))
    private val sut = ScrollStateDataStore(store, clock)

    @Before
    fun setUp() {
        file.delete()
    }

    @After
    fun tearDown() {
        scope.cancel()
        file.delete()
    }

    @Test
    fun `guarda y lee el modo con sus noches`() = runTest {
        val state = ModeState(
            phase = ModePhase.SLEEPING,
            startedAt = Instant.parse("2026-12-30T21:30:00Z"),
            nights = listOf(
                NightRecord(LocalDate.of(2026, 12, 30), Instant.parse("2026-12-29T22:00:00Z"), Instant.parse("2026-12-30T06:00:00Z")),
            ),
        )

        sut.updateMode { state }

        assertThat(sut.readMode()).isEqualTo(state)
        assertThat(sut.mode.first()).isEqualTo(state)
    }

    @Test
    fun `al guardar quita las noches de mas de sesenta dias`() = runTest {
        val today = LocalDate.of(2026, 12, 30)
        val old = NightRecord(today.minusDays(61), Instant.EPOCH, Instant.EPOCH)
        val recent = NightRecord(today.minusDays(5), Instant.EPOCH, Instant.EPOCH)

        sut.updateMode { ModeState(nights = listOf(old, recent)) }

        assertThat(sut.readMode().nights).containsExactly(recent)
    }

    @Test
    fun `dos cambios a la vez no se pisan`() = runTest {
        val first = LocalDate.of(2026, 12, 1)
        (0L until 20L).map { day ->
            scope.launch { sut.updateMode { it.copy(nights = it.nights + NightRecord(first.plusDays(day), Instant.EPOCH, Instant.EPOCH)) } }
        }.joinAll()

        assertThat(sut.readMode().nights).hasSize(20)
    }

    @Test
    fun `un estado guardado ilegible es ningun modo y no rompe`() = runTest {
        store.edit { it[stringPreferencesKey("mode")] = "esto no es json" }

        assertThat(sut.readMode()).isEqualTo(ModeState())
        assertThat(sut.mode.first()).isEqualTo(ModeState())
    }

    @Test
    fun `las duraciones se recuerdan con defecto de treinta y cincuenta`() = runTest {
        assertThat(ScrollStateDataStore(store, clock).readMode()).isEqualTo(ModeState())
        val config = ConfigDataStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = {
                File(file.parentFile, "cfg-${System.nanoTime()}.preferences_pb")
            }),
            StoreHealth(),
            clock,
        )
        assertThat(config.settings.first().beforeSleepMinutes).isEqualTo(30)
        assertThat(config.settings.first().focusMinutes).isEqualTo(50)

        config.updateSettings { it.copy(beforeSleepMinutes = 90, focusMinutes = 0) }

        assertThat(config.settings.first().beforeSleepMinutes).isEqualTo(90)
        assertThat(config.settings.first().focusMinutes).isEqualTo(0)
    }
}
