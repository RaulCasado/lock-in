package com.raul.lockin.quiet

import android.app.AlarmManager
import android.app.Application
import android.app.AutomaticZenRule
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.Condition
import android.service.notification.StatusBarNotification
import android.service.notification.ZenPolicy
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.MainActivity
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.startBeforeSleep
import com.raul.lockin.core.domain.mode.startFocus
import com.raul.lockin.core.domain.mode.stopEarly
import com.raul.lockin.core.domain.mode.wake
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.testing.FakeAppInfoProvider
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeModeStateStore
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [FakeZenShadow::class])
class QuietSyncTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager: NotificationManager = context.getSystemService(NotificationManager::class.java)
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val zone = ZoneId.of("Europe/Madrid")
    private val clock = FakeClock(zone = zone).also { it.set(LocalDateTime.of(2026, 11, 14, 23, 0)) }

    @Before
    fun reset() {
        ShadowNotificationManager.reset()
        FakeZenShadow.reset()
        shadowOf(manager).setNotificationPolicyAccessGranted(false)
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "")
    }

    @Test
    fun `concentrado crea una regla prioritaria con la politica pedida y su siguiente final`() = runBlocking {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.grantDnd()
        h.sync.syncNow()

        val id = manager.automaticZenRules.keys.single()
        val rule = manager.automaticZenRules.getValue(id)
        assertThat(rule.name).isEqualTo("Lock In")
        assertThat(rule.interruptionFilter).isEqualTo(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertThat(rule.isEnabled).isTrue()
        assertThat(rule.configurationActivity).isEqualTo(ComponentName(context, MainActivity::class.java))
        assertThat(rule.conditionId.scheme).isEqualTo(Condition.SCHEME)
        val policy = rule.zenPolicy!!
        assertThat(policy.priorityCategoryAlarms).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(policy.priorityCategoryMedia).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(policy.priorityCategoryCalls).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(policy.priorityCallSenders).isEqualTo(ZenPolicy.PEOPLE_TYPE_STARRED)
        assertThat(policy.priorityCategoryMessages).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(policy.priorityMessageSenders).isEqualTo(ZenPolicy.PEOPLE_TYPE_STARRED)
        assertThat(policy.priorityCategoryRepeatCallers).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(policy.priorityCategoryConversations).isEqualTo(ZenPolicy.STATE_DISALLOW)
        assertThat(policy.priorityCategoryReminders).isEqualTo(ZenPolicy.STATE_DISALLOW)
        assertThat(policy.priorityCategoryEvents).isEqualTo(ZenPolicy.STATE_DISALLOW)
        assertThat(policy.priorityCategorySystem).isEqualTo(ZenPolicy.STATE_DISALLOW)
        assertThat(policy.visualEffectNotificationList).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(policy.visualEffectStatusBar).isEqualTo(ZenPolicy.STATE_ALLOW)
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_TRUE)
        assertThat(FakeZenShadow.conditions.getValue(id).id).isEqualTo(rule.conditionId)
        val alarm = shadowOf(alarmManager).scheduledAlarms.single()
        assertThat(alarm.isAllowWhileIdle).isTrue()
        assertThat(alarm.triggerAtMs).isEqualTo(clock.now().plus(Duration.ofMinutes(50)).toEpochMilli())
    }

    @Test
    fun `antes de dormir la apaga y al llegar la hora la enciende hasta las dieciseis horas`() = runBlocking {
        val h = harness(ModeState().startBeforeSleep(clock.now(), 30))
        h.grantDnd()
        h.sync.syncNow()

        val id = manager.automaticZenRules.keys.single()
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_FALSE)
        assertThat(shadowOf(alarmManager).scheduledAlarms.single().triggerAtMs)
            .isEqualTo(clock.now().plus(Duration.ofMinutes(30)).toEpochMilli())

        clock.advanceBy(Duration.ofMinutes(30))
        h.sync.syncNow()
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_TRUE)
        assertThat(shadowOf(alarmManager).scheduledAlarms.single().triggerAtMs)
            .isEqualTo(clock.now().plus(Duration.ofHours(16)).toEpochMilli())

        clock.advanceBy(Duration.ofHours(16))
        h.sync.syncNow()
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_FALSE)
        assertThat(shadowOf(alarmManager).scheduledAlarms).isEmpty()
    }

    @Test
    fun `primera hora y sin modo mantienen la regla apagada`() = runBlocking {
        val sleeping = ModeState().startBeforeSleep(clock.now(), 0)
        clock.advanceBy(Duration.ofHours(8))
        val h = harness(sleeping.wake(clock.now(), zone, 60))
        h.grantDnd()

        h.sync.syncNow()
        val id = manager.automaticZenRules.keys.single()
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_FALSE)
        assertThat(shadowOf(alarmManager).scheduledAlarms.single().triggerAtMs)
            .isEqualTo(clock.now().plus(Duration.ofMinutes(60)).toEpochMilli())

        clock.advanceBy(Duration.ofMinutes(60))
        h.sync.syncNow()
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_FALSE)
        assertThat(shadowOf(alarmManager).scheduledAlarms).isEmpty()
    }

    @Test
    fun `sync repetida no crea dos reglas y volver a crear tras borrarla la recrea`() = runBlocking {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.grantDnd()

        h.sync.syncNow()
        h.sync.syncNow()
        assertThat(manager.automaticZenRules).hasSize(1)
        val old = manager.automaticZenRules.keys.single()

        manager.removeAutomaticZenRule(old)
        h.sync.syncNow()

        val recreated = manager.automaticZenRules.keys.single()
        assertThat(recreated).isNotEqualTo(old)
        assertThat(FakeZenShadow.states[recreated]).isEqualTo(Condition.STATE_TRUE)
    }

    @Test
    fun `una regla desactivada en ajustes se respeta`() = runBlocking {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.grantDnd()
        val disabled = AutomaticZenRule(
            "Lock In",
            null,
            ComponentName(context, MainActivity::class.java),
            Uri.parse("condition://com.raul.lockin/old"),
            ZenPolicy.Builder().build(),
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            false,
        )
        val id = manager.addAutomaticZenRule(disabled)

        h.sync.syncNow()

        assertThat(manager.automaticZenRules.keys).containsExactly(id)
        assertThat(manager.getAutomaticZenRule(id).isEnabled).isFalse()
        assertThat(FakeZenShadow.states).isEmpty()
    }

    @Test
    fun `cambiar la politica con un modo en marcha actualiza la regla sin crear otra`() = runBlocking {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.grantDnd()
        h.sync.syncNow()
        val id = manager.automaticZenRules.keys.single()

        h.config.updateSettings { it.copy(callsWho = SoundWho.ALL, messagesWho = SoundWho.NOBODY, repeatCallers = false) }
        h.sync.syncNow()

        assertThat(manager.automaticZenRules.keys).containsExactly(id)
        val policy = manager.getAutomaticZenRule(id).zenPolicy!!
        assertThat(policy.priorityCallSenders).isEqualTo(ZenPolicy.PEOPLE_TYPE_ANYONE)
        assertThat(policy.priorityCategoryMessages).isEqualTo(ZenPolicy.STATE_DISALLOW)
        assertThat(policy.priorityCategoryRepeatCallers).isEqualTo(ZenPolicy.STATE_DISALLOW)
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_TRUE)
    }

    @Test
    fun `sin permiso no falla y con un SecurityException tampoco`() = runBlocking {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.sync.syncNow()
        assertThat(shadowOf(alarmManager).scheduledAlarms).hasSize(1)

        h.grantDnd()
        FakeZenShadow.throwSecurity = true
        h.sync.syncNow()
        assertThat(shadowOf(alarmManager).scheduledAlarms).hasSize(1)

        FakeZenShadow.throwSecurity = false
        assertThat(manager.automaticZenRules).hasSize(1)
    }

    @Test
    fun `al terminar el modo se limpian los avisos reflejados`() = runBlocking {
        val app = "com.example.chat"
        val h = harness(ModeState().startFocus(clock.now(), 50), AppSettings(appAlertsEnabled = true, appAlertsPackages = listOf(app)))
        h.grantDnd()
        val notification = Notification.Builder(context, "original")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Secreto reconocible")
            .setContentText("cuerpo privado")
            .setContentIntent(PendingIntent.getActivity(context, 1, Intent("abrir"), PendingIntent.FLAG_IMMUTABLE))
            .build()
        val sbn = StatusBarNotification(app, app, 1, "t1", 10001, 0, 0, notification, UserHandle.getUserHandleForUid(0), 0L)
        h.sync.handlePosted(sbn, muted = true)
        assertThat(shadowOf(manager).allNotifications).hasSize(1)

        h.modes.value = h.modes.value.stopEarly(clock.now(), zone)
        h.sync.syncNow()

        assertThat(shadowOf(manager).allNotifications).isEmpty()
        assertThat(FakeZenShadow.states.values.single()).isEqualTo(Condition.STATE_FALSE)
    }

    @Test
    fun `cambiar el modo o los ajustes desde cualquier sitio se aplica solo`() = runBlocking {
        val h = harness(ModeState().startBeforeSleep(clock.now(), 0))
        h.grantDnd()
        h.sync.start()
        val id = manager.automaticZenRules.keys.single()
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_TRUE)

        h.config.updateSettings { it.copy(callsWho = SoundWho.ALL) }
        assertThat(manager.getAutomaticZenRule(id).zenPolicy!!.priorityCallSenders).isEqualTo(ZenPolicy.PEOPLE_TYPE_ANYONE)

        clock.advanceBy(Duration.ofHours(8))
        h.modes.updateMode { it.wake(clock.now(), zone, 60) }
        assertThat(FakeZenShadow.states[id]).isEqualTo(Condition.STATE_FALSE)
    }

    @Test
    fun `dos sync a la vez acaban con el ultimo modo`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val modes = FakeModeStateStore(ModeState().startFocus(clock.now(), 50))
        val slow = object : ModeStateStore by modes {
            private var reads = 0
            override suspend fun readMode() = modes.readMode().also { if (reads++ == 0) gate.await() }
        }
        val h = harness(ModeState())
        h.grantDnd()
        val sync = quietSync(h.config, slow)
        val first = launch(Dispatchers.Unconfined) { sync.syncNow() }
        modes.value = modes.value.stopEarly(clock.now(), zone)
        val second = launch(Dispatchers.Unconfined) { sync.syncNow() }
        gate.complete(Unit)
        joinAll(first, second)

        assertThat(manager.automaticZenRules).hasSize(1)
        assertThat(FakeZenShadow.states.values.single()).isEqualTo(Condition.STATE_FALSE)
    }

    @Test
    fun `repasar sin cambios no reescribe la regla`() = runBlocking {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.grantDnd()
        h.sync.syncNow()
        val before = manager.automaticZenRules.values.single()

        h.sync.syncNow()

        assertThat(manager.automaticZenRules.values.single()).isSameInstanceAs(before)
    }

    @Test
    fun `avisa al acabar para que la alarma no se quede a medias`() {
        val h = harness(ModeState().startFocus(clock.now(), 50))
        h.grantDnd()
        var state: Int? = null
        h.sync.sync { state = FakeZenShadow.states.values.single() }
        assertThat(state).isEqualTo(Condition.STATE_TRUE)
    }

    private fun quietSync(config: FakeConfigRepository, modes: ModeStateStore) =
        AndroidQuietSync(context, config, modes, clock, FakeAppInfoProvider(), CoroutineScope(Dispatchers.Unconfined))

    private fun harness(mode: ModeState, settings: AppSettings = AppSettings()): Harness {
        val listener = ComponentName(context, LockInNotificationListener::class.java).flattenToString()
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", listener)
        val config = FakeConfigRepository(LockInConfig(settings = settings))
        val modes = FakeModeStateStore(mode)
        return Harness(config, modes, quietSync(config, modes))
    }

    private data class Harness(
        val config: FakeConfigRepository,
        val modes: FakeModeStateStore,
        val sync: AndroidQuietSync,
    ) {
        fun grantDnd() {
            val context = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationPolicyAccessGranted(true)
        }
    }
}

@Implements(NotificationManager::class)
class FakeZenShadow : ShadowNotificationManager() {
    companion object {
        val states = mutableMapOf<String, Int>()
        val conditions = mutableMapOf<String, Condition>()
        var throwSecurity = false

        fun reset() {
            states.clear()
            conditions.clear()
            throwSecurity = false
        }
    }

    @Implementation
    fun setAutomaticZenRuleState(id: String, condition: Condition) {
        if (throwSecurity) throw SecurityException("denied")
        states[id] = condition.state
        conditions[id] = condition
    }

    @Implementation
    fun getAutomaticZenRuleState(id: String): Int = states[id] ?: Condition.STATE_UNKNOWN
}
