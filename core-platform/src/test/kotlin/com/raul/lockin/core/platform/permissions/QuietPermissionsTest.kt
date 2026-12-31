package com.raul.lockin.core.platform.permissions

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.setup.AndroidSetupChecker
import java.time.Instant
import java.time.ZoneId
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuietPermissionsTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)

    @Before
    fun reset() {
        shadowOf(manager).setNotificationPolicyAccessGranted(false)
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
    }

    @Test
    fun `no molestar se lee del gestor de notificaciones`() {
        assertThat(context.hasNotificationPolicyAccess()).isFalse()
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        assertThat(context.hasNotificationPolicyAccess()).isTrue()
    }

    @Test
    fun `el acceso a avisos exige nuestro componente apuntado`() {
        val other = ComponentName("com.example.otra", "com.example.otra.Listener")
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", other.flattenToString())
        assertThat(context.hasNotificationListenerAccess()).isFalse()

        val ours = ComponentName(context.packageName, "com.raul.lockin.quiet.LockInNotificationListener")
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "${other.flattenToString()}:${ours.flattenToString()}",
        )
        assertThat(context.hasNotificationListenerAccess()).isTrue()
    }

    @Test
    fun `el setup recoge los dos accesos reales`() {
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        val ours = ComponentName(context.packageName, "com.raul.lockin.quiet.LockInNotificationListener")
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", ours.flattenToString())
        val clock = object : Clock {
            override fun now(): Instant = Instant.parse("2026-12-30T22:00:00Z")
            override fun zoneId(): ZoneId = ZoneId.of("Europe/Madrid")
            override fun isAutomatic(): Boolean = true
        }
        val probe = object : AccessibilityProbe {
            override fun state(): AccessibilityState = AccessibilityState.DISABLED
        }

        val snapshot = AndroidSetupChecker(context, probe, clock).check()

        assertThat(snapshot.dndAccessGranted).isTrue()
        assertThat(snapshot.notificationListenerGranted).isTrue()
    }
}
