package com.raul.lockin.monitor

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.grayscale.AndroidGrayscaleController
import com.raul.lockin.core.platform.grayscale.GrayscaleController
import com.raul.lockin.core.platform.grayscale.GrayscaleState
import com.raul.lockin.core.platform.grayscale.GrayscaleStateStore
import com.raul.lockin.core.platform.grayscale.SecureSettings
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.protection.AccessibilityRestarter
import com.raul.lockin.core.platform.protection.ProtectionLevel
import com.raul.lockin.core.platform.protection.ProtectionStateStore
import com.raul.lockin.core.platform.protection.ProtectionStatus
import com.raul.lockin.core.platform.protection.ProtectionStatusProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Test

class WatchdogRunnerTest {

    private val secureSettings = InMemorySecureSettings()
    private val grayscaleState = InMemoryGrayscaleStateStore()
    private val grayscale = AndroidGrayscaleController(secureSettings, grayscaleState)
    private val statusStore = ProtectionStateStore()
    private val status = ProtectionStatus(
        level = ProtectionLevel.DEGRADED,
        accessibility = AccessibilityState.DISABLED,
        usageAccessGranted = true,
    )

    @Test
    fun `watchdog publishes degraded status when accessibility is off`() = runTest {
        val result = runner().run()

        assertThat(result.level).isEqualTo(ProtectionLevel.DEGRADED)
        assertThat(statusStore.status.value).isEqualTo(status)
        assertThat(secureSettings.writes).isEqualTo(0)
    }

    @Test
    fun `el repaso de fondo no quita el gris con scroll delante`() = runTest {
        secureSettings.values[DALTONIZER] = 12
        secureSettings.values[DALTONIZER_ENABLED] = 1
        grayscale.set(true)

        runner().run()

        assertThat(secureSettings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(secureSettings.values[DALTONIZER]).isEqualTo(0)
    }

    @Test
    fun `el repaso de fondo devuelve el color tras reiniciarse el proceso`() = runTest {
        secureSettings.values[DALTONIZER] = 12
        secureSettings.values[DALTONIZER_ENABLED] = 1
        AndroidGrayscaleController(secureSettings, grayscaleState).set(true)

        runner(AndroidGrayscaleController(secureSettings, grayscaleState)).run()

        assertThat(secureSettings.values[DALTONIZER]).isEqualTo(12)
        assertThat(secureSettings.values[DALTONIZER_ENABLED]).isEqualTo(1)
    }

    private fun runner(controller: GrayscaleController = grayscale) = WatchdogRunner(
        importer = FakeImporter(),
        grayscaleController = controller,
        statusProvider = object : ProtectionStatusProvider {
            override fun current(): ProtectionStatus = status
        },
        statusStore = statusStore,
        guardian = AccessibilityGuardian(accessibility, accessibility, NoAlerts, FixedClock),
    )

    private val accessibility = object : AccessibilityProbe, AccessibilityRestarter {
        override fun state(): AccessibilityState = AccessibilityState.DISABLED
        override fun canRestart(): Boolean = false
        override suspend fun restart(): Boolean = false
    }

    private object NoAlerts : ProtectionAlerts {
        override fun show(state: AccessibilityState) = Unit
        override fun clear() = Unit
    }

    @Test
    fun `boot actions only react to boot package update and unlock`() {
        assertThat(BootAction.shouldStart(android.content.Intent.ACTION_BOOT_COMPLETED)).isTrue()
        assertThat(BootAction.shouldStart(android.content.Intent.ACTION_MY_PACKAGE_REPLACED)).isTrue()
        assertThat(BootAction.shouldStart(android.content.Intent.ACTION_USER_UNLOCKED)).isTrue()
        assertThat(BootAction.shouldStart(android.content.Intent.ACTION_SCREEN_ON)).isFalse()
    }

    private class FakeImporter : UsageImporter {
        override suspend fun import(): ImportResult = ImportResult.UpToDate
    }

    /** Stands in for Settings.Secure, the only part that needs a device. */
    private class InMemorySecureSettings : SecureSettings {
        val values = mutableMapOf<String, Int>()
        var writes = 0
        override fun getInt(name: String, default: Int): Int = values[name] ?: default
        override fun putInt(name: String, value: Int): Boolean {
            writes += 1
            values[name] = value
            return true
        }

        override fun hasWritePermission(): Boolean = true
    }

    private class InMemoryGrayscaleStateStore : GrayscaleStateStore {
        private var state: GrayscaleState? = null
        override suspend fun read(): GrayscaleState? = state
        override suspend fun save(state: GrayscaleState) {
            this.state = state
        }

        override suspend fun clear() {
            state = null
        }
    }

    private companion object {
        const val DALTONIZER = "accessibility_display_daltonizer"
        const val DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
        val FixedClock = object : Clock {
            override fun now(): Instant = Instant.parse("2026-11-14T22:00:00Z")
            override fun zoneId(): ZoneId = ZoneId.of("Europe/Madrid")
            override fun today(): LocalDate = LocalDate.of(2026, 11, 14)
        }
    }
}
