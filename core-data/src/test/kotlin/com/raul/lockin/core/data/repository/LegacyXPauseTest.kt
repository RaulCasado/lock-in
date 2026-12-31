package com.raul.lockin.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import java.time.Instant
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
class LegacyXPauseTest {

    private lateinit var database: LockInDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LockInDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `una pausa guardada con X_VIDEO se lee sin fallar`() = runTest {
        database.pauseEventDao().insert(
            PauseEventEntity(
                timestamp = 1_000,
                packageName = "com.twitter.android",
                surface = "X_VIDEO",
                reason = PauseReason.SURFACE.name,
                action = PauseAction.SHOWN.name,
                durationSec = 10,
            ),
        )
        val repository = RoomPauseEventRepository(database.pauseEventDao())

        val events = repository.observeSince(Instant.ofEpochMilli(0)).first()

        assertThat(events).hasSize(1)
        assertThat(events.single().surface).isNull()
        assertThat(events.single().reason).isEqualTo(PauseReason.SURFACE)
        assertThat(events.single().action).isEqualTo(PauseAction.SHOWN)
    }
}
