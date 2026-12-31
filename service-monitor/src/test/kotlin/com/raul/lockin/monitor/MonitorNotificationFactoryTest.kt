package com.raul.lockin.monitor

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.protection.AccessibilityState.DISABLED
import com.raul.lockin.core.model.protection.AccessibilityState.RUNNING
import com.raul.lockin.core.model.protection.AccessibilityState.STOPPED
import com.raul.lockin.core.platform.protection.ProtectionLevel
import com.raul.lockin.core.platform.protection.ProtectionStatus
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MonitorNotificationFactoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val factory = MonitorNotificationFactory(context)

    @Test
    fun `active status shows protection active`() {
        val notification = factory.build(ProtectionStatus(ProtectionLevel.ACTIVE, RUNNING, true))

        assertThat(notification.extras.getString(Notification.EXTRA_TITLE))
            .isEqualTo(context.getString(R.string.monitor_title_active))
        assertThat(notification.extras.getString(Notification.EXTRA_TEXT))
            .contains(context.getString(R.string.monitor_body_active))
    }

    @Test
    fun `accessibility off shows degraded reason`() {
        val notification = factory.build(ProtectionStatus(ProtectionLevel.DEGRADED, DISABLED, true))

        assertThat(notification.extras.getString(Notification.EXTRA_TITLE))
            .isEqualTo(context.getString(R.string.monitor_title_degraded))
        assertThat(notification.extras.getString(Notification.EXTRA_TEXT))
            .contains(context.getString(R.string.monitor_reason_accessibility))
    }

    @Test
    fun `usage off shows usage reason`() {
        val notification = factory.build(ProtectionStatus(ProtectionLevel.DEGRADED, RUNNING, false))

        assertThat(notification.extras.getString(Notification.EXTRA_TEXT))
            .contains(context.getString(R.string.monitor_reason_usage))
    }

    /** A stopped service must never say "Protección activa" while nothing pauses. */
    @Test
    fun `a stopped service never shows protection active`() {
        val notification = factory.build(ProtectionStatus(ProtectionLevel.DEGRADED, STOPPED, true))

        assertThat(notification.extras.getString(Notification.EXTRA_TITLE))
            .isEqualTo(context.getString(R.string.monitor_title_degraded))
        assertThat(notification.extras.getString(Notification.EXTRA_TEXT))
            .contains(context.getString(R.string.monitor_reason_stopped))
    }
}
