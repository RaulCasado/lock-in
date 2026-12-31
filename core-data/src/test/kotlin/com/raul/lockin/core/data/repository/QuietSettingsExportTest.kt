package com.raul.lockin.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.data.testing.TestConfigRepository
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.SoundWho
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuietSettingsExportTest {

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
    fun `la copia json lleva llamadas mensajes doble llamada y apps elegidas`() = runTest {
        val repository = ExportRepositoryImpl(
            dailyMetricsDao = database.dailyMetricsDao(),
            checkInDao = database.checkInDao(),
            pauseEventDao = database.pauseEventDao(),
            configRepository = TestConfigRepository(
                LockInConfig(
                    settings = AppSettings(
                        callsWho = SoundWho.CONTACTS,
                        messagesWho = SoundWho.NOBODY,
                        repeatCallers = false,
                        appAlertsEnabled = true,
                        appAlertsPackages = listOf("com.example.chat"),
                    ),
                ),
            ),
            clock = TestClock(),
        )

        val json = repository.buildJson()

        assertThat(json).contains("\"callsWho\":\"CONTACTS\"")
        assertThat(json).contains("\"messagesWho\":\"NOBODY\"")
        assertThat(json).contains("\"repeatCallers\":false")
        assertThat(json).contains("\"appAlertsEnabled\":true")
        assertThat(json).contains("\"appAlertsPackages\":[\"com.example.chat\"]")
    }
}
