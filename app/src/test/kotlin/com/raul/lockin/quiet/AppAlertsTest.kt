package com.raul.lockin.quiet

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.startBeforeSleep
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.testing.FakeAppInfoProvider
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeModeStateStore
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class AppAlertsTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)
    private val clock = FakeClock(zone = ZoneId.of("Europe/Madrid")).also { it.set(LocalDateTime.of(2026, 11, 14, 23, 0)) }
    private val packageName = "com.example.chat"

    private fun settings(enabled: Boolean = true, packages: List<String> = listOf(packageName)) =
        AppSettings(appAlertsEnabled = enabled, appAlertsPackages = packages)

    private fun setup(
        appSettings: AppSettings = settings(),
        mode: ModeState = ModeState().startBeforeSleep(clock.now(), 0),
        grantDnd: Boolean = true,
        grantListener: Boolean = true,
    ): AndroidQuietSync {
        shadowOf(manager).setNotificationPolicyAccessGranted(grantDnd)
        val listener = ComponentName(context, LockInNotificationListener::class.java).flattenToString()
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", if (grantListener) listener else "")
        return AndroidQuietSync(
            context,
            FakeConfigRepository(LockInConfig(settings = appSettings)),
            FakeModeStateStore(mode),
            clock,
            FakeAppInfoProvider(mapOf(packageName to "Chat")),
            CoroutineScope(Dispatchers.Unconfined),
        )
    }

    @Before
    fun reset() {
        shadowOf(manager).setNotificationPolicyAccessGranted(false)
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
    }

    @Test
    fun `un aviso de una app elegida suena en nuestro canal y abre el original sin copiar su texto`() = runBlocking {
        val quiet = setup()
        val sbn = sbn(key = "t1", notification = notification(action = "abrir-original"))

        quiet.handlePosted(sbn, muted = true)

        val ours = shadowOf(manager).allNotifications.single()
        assertThat(ours.extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("Chat")
        assertThat(ours.extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo("Aviso nuevo")
        assertThat(shadowOf(ours.contentIntent).savedIntent.action).isEqualTo("abrir-original")
        assertThat(ours.extras.toString()).doesNotContain("Secreto reconocible")
        assertThat(ours.extras.toString()).doesNotContain("cuerpo privado")
        assertThat(manager.getNotificationChannel(AndroidQuietSync.CHANNEL_ID).canBypassDnd()).isTrue()
    }

    @Test
    fun `es un solo aviso por app y se quita al desaparecer el ultimo original`() = runBlocking {
        val quiet = setup()
        val first = sbn(key = "t1", notification = notification(action = "uno"))
        val second = sbn(key = "t2", notification = notification(action = "dos"))

        quiet.handlePosted(first, muted = true)
        quiet.handlePosted(second, muted = true)
        assertThat(shadowOf(manager).allNotifications).hasSize(1)

        quiet.handleRemoved(first)
        assertThat(shadowOf(manager).allNotifications).hasSize(1)
        quiet.handleRemoved(second)
        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun `una actualizacion con only alert once de una clave que ya aviso no vuelve a sonar`() = runBlocking {
        val quiet = setup()
        quiet.handlePosted(sbn(key = "t1", notification = notification(action = "primero")), muted = true)
        assertThat(action()).isEqualTo("primero")

        quiet.handlePosted(sbn(key = "t1", notification = notification(action = "silencio", onlyAlertOnce = true)), muted = true)
        assertThat(action()).isEqualTo("primero")

        quiet.handlePosted(sbn(key = "t2", notification = notification(action = "nueva", onlyAlertOnce = true)), muted = true)
        assertThat(action()).isEqualTo("nueva")
    }

    @Test
    fun `lo que la app manda en silencio no suena`() {
        assertThat(mutedByQuiet(passes = false, importance = NotificationManager.IMPORTANCE_DEFAULT)).isTrue()
        assertThat(mutedByQuiet(passes = false, importance = NotificationManager.IMPORTANCE_LOW)).isFalse()
        assertThat(mutedByQuiet(passes = true, importance = NotificationManager.IMPORTANCE_HIGH)).isFalse()
    }

    @Test
    fun `un aviso permanente no deja el nuestro puesto cuando ya se leyo el mensaje`() = runBlocking {
        val quiet = setup()
        val message = sbn(key = "t1", notification = notification())
        quiet.handlePosted(sbn(key = "fijo", notification = notification(ongoing = true)), muted = true)
        quiet.handlePosted(message, muted = true)

        quiet.handleRemoved(message)

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun `no avisa sin acceso sin modo o si no esta elegida`() = runBlocking {
        setup(grantDnd = false).handlePosted(sbn(key = "t1", notification = notification()), muted = true)
        assertThat(shadowOf(manager).allNotifications).isEmpty()

        setup(grantListener = false).handlePosted(sbn(key = "t2", notification = notification()), muted = true)
        assertThat(shadowOf(manager).allNotifications).isEmpty()

        setup(settings(packages = listOf("com.otra"))).handlePosted(sbn(key = "t3", notification = notification()), muted = true)
        assertThat(shadowOf(manager).allNotifications).isEmpty()

        setup(mode = ModeState()).handlePosted(sbn(key = "t4", notification = notification()), muted = true)
        assertThat(shadowOf(manager).allNotifications).isEmpty()

        setup(settings(enabled = false)).handlePosted(sbn(key = "t5", notification = notification()), muted = true)
        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun `grupo permanente multimedia y lo que ya puede sonar no se duplican`() = runBlocking {
        val quiet = setup(settings(packages = listOf(packageName, context.packageName)))
        listOf(notification(groupSummary = true), notification(ongoing = true), notification(media = true))
            .forEachIndexed { index, n -> quiet.handlePosted(sbn(key = "t$index", notification = n), muted = true) }
        quiet.handlePosted(sbn(key = "sonado", notification = notification()), muted = false)
        quiet.handlePosted(sbn(pkg = context.packageName, key = "propio", notification = notification()), muted = true)

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun `el codigo de avisos no lee titulo texto remitente ni extras`() {
        val source = File("src/main/kotlin/com/raul/lockin/quiet/QuietSync.kt").readText()

        assertThat(source).doesNotContain("EXTRA_TEXT")
        assertThat(source).doesNotContain("EXTRA_TITLE")
        assertThat(source).doesNotContain("extras")
        assertThat(source).doesNotContain("Log.")
    }

    private fun action(): String {
        val notification = shadowOf(manager).allNotifications.single()
        return shadowOf(notification.contentIntent).savedIntent.action.orEmpty()
    }

    private fun notification(
        action: String = "abrir",
        groupSummary: Boolean = false,
        ongoing: Boolean = false,
        media: Boolean = false,
        onlyAlertOnce: Boolean = false,
    ): Notification {
        val pending = PendingIntent.getActivity(
            context,
            action.hashCode(),
            Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(context, "original")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Secreto reconocible")
            .setContentText("cuerpo privado")
            .setContentIntent(pending)
            .setGroupSummary(groupSummary)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setCategory(if (media) Notification.CATEGORY_TRANSPORT else null)
            .build()
    }

    private fun sbn(pkg: String = packageName, key: String = "t1", notification: Notification): StatusBarNotification {
        val id = key.hashCode()
        return StatusBarNotification(pkg, pkg, id, key, 10001, 0, 0, notification, UserHandle.getUserHandleForUid(0), 0L)
    }
}
