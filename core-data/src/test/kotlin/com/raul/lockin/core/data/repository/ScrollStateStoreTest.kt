package com.raul.lockin.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.domain.time.Clock
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class ScrollStateStoreTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var store: ScrollStateDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-scroll").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = createDataStore(scope)
        store = ScrollStateDataStore(dataStore, FixedClock)
    }

    @After
    fun tearDown() {
        scope.cancelAndJoinBlocking()
        directory.deleteRecursively()
    }

    @Test
    fun `an empty store starts with no spending`() = runTest {
        assertThat(store.read()).isEqualTo(ScrollState())
    }

    @Test
    fun `a saved state survives a round trip`() = runTest {
        val state = ScrollState(
            day = LocalDate.of(2026, 12, 27),
            shifts = 2,
            spent = Duration.ofMillis(4_321),
            closedUntil = Instant.parse("2026-12-27T16:30:00Z"),
        )

        store.save(state)

        assertThat(store.read()).isEqualTo(state)
    }

    @Test
    fun `another store on the same file reads what was saved`() = runTest {
        val state = ScrollState(
            day = LocalDate.of(2026, 12, 27),
            shifts = 1,
            spent = Duration.ofSeconds(90),
            closedUntil = Instant.parse("2026-12-27T16:30:00Z"),
        )
        store.save(state)
        scope.cancelAndJoinBlocking()
        val secondScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val second = ScrollStateDataStore(createDataStore(secondScope), FixedClock)
            assertThat(second.read()).isEqualTo(state)
        } finally {
            secondScope.cancelAndJoinBlocking()
        }
    }

    private fun createDataStore(owner: CoroutineScope): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = owner,
        produceFile = { File(directory, "scroll_state.preferences_pb") },
    )

    private fun CoroutineScope.cancelAndJoinBlocking() {
        val job = coroutineContext[Job]
        runBlocking { job?.cancelAndJoin() }
    }
}

private object FixedClock : Clock {
    override fun now(): Instant = Instant.parse("2026-11-14T10:00:00Z")
    override fun zoneId(): ZoneId = ZoneId.of("Europe/Madrid")
}
