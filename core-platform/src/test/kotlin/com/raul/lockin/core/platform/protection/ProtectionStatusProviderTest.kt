package com.raul.lockin.core.platform.protection

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Instant
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProtectionStatusProviderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val usage = FakeUsageReader()
    private val store = ProtectionStateStore()
    private val heartbeat = AccessibilityHeartbeat()
    private val provider = AndroidProtectionStatusProvider(AndroidAccessibilityControl(context, heartbeat), usage, store)

    @Before
    fun setUp() {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "${context.packageName}/${AndroidAccessibilityControl.SERVICE_CLASS}",
        )
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        heartbeat.onConnected()
    }

    @Test
    fun `connected service and usage access means active`() {
        assertThat(provider.current().level).isEqualTo(ProtectionLevel.ACTIVE)
        assertThat(provider.current().healthy).isTrue()
    }

    /**
     * HyperOS's cleaner killed the process; Android kept the service in the
     * settings but marked it as crashed and never bound it again. This provider read only the
     * settings, so it said "Protección activa" while nothing paused.
     */
    @Test
    fun `listed in the settings but not connected is degraded, not active`() {
        heartbeat.onDisconnected()

        val status = provider.current()

        assertThat(status.level).isEqualTo(ProtectionLevel.DEGRADED)
        assertThat(status.accessibility).isEqualTo(AccessibilityState.STOPPED)
    }

    @Test
    fun `accessibility off degrades watchdog status`() {
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")

        val status = provider.current()

        assertThat(status.level).isEqualTo(ProtectionLevel.DEGRADED)
        assertThat(status.accessibility).isEqualTo(AccessibilityState.DISABLED)
    }

    @Test
    fun `another package that starts with our name does not count as ours`() {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "${context.packageName}x/${AndroidAccessibilityControl.SERVICE_CLASS}",
        )

        assertThat(provider.current().accessibility).isEqualTo(AccessibilityState.DISABLED)
    }

    @Test
    fun `usage permission off degrades status`() {
        usage.permission = false

        val status = provider.current()

        assertThat(status.level).isEqualTo(ProtectionLevel.DEGRADED)
        assertThat(status.usageAccessGranted).isFalse()
    }

    @Test
    fun `bad overlay degrades status`() {
        store.reportOverlayError("bad_token")

        val status = provider.current()

        assertThat(status.level).isEqualTo(ProtectionLevel.DEGRADED)
        assertThat(status.overlayError).isEqualTo("bad_token")
    }

    private class FakeUsageReader(var permission: Boolean = true) : UsageEventReader {
        override fun isPermissionGranted(): Boolean = permission
        override fun isUserUnlocked(): Boolean = true
        override fun isScreenInteractive(): Boolean = true
        override fun readEvents(begin: Instant, end: Instant) = emptyList<com.raul.lockin.core.model.usage.UsageEvent>()
    }
}
