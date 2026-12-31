package com.raul.lockin.quiet

import android.app.AlarmManager
import android.app.AutomaticZenRule
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.service.notification.Condition
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.service.notification.ZenPolicy
import com.raul.lockin.MainActivity
import com.raul.lockin.R
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.domain.mode.nextChange
import com.raul.lockin.core.domain.mode.shouldSilence
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.core.platform.apps.AppInfoProvider
import com.raul.lockin.core.platform.coroutines.ApplicationScope
import com.raul.lockin.core.platform.permissions.hasNotificationListenerAccess
import com.raul.lockin.core.platform.permissions.hasNotificationPolicyAccess
import com.raul.lockin.work.BootReceiver
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun interface QuietSync {
    fun sync(done: () -> Unit)
    fun sync() = sync {}
}

@Singleton
class AndroidQuietSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val configRepository: ConfigRepository,
    private val modes: ModeStateStore,
    private val clock: Clock,
    private val appInfo: AppInfoProvider,
    @param:ApplicationScope private val scope: CoroutineScope,
) : QuietSync {
    private val uri = Uri.parse("condition://${context.packageName}/quiet")
    private val name = context.getString(R.string.app_name)
    private val mutex = Mutex()
    private val active = mutableMapOf<String, MutableSet<String>>()

    fun start() {
        scope.launch { combine(modes.mode, configRepository.settings) { _, _ -> }.collect { syncNow() } }
    }

    override fun sync(done: () -> Unit) {
        scope.launch {
            try {
                syncNow()
            } finally {
                done()
            }
        }
    }

    fun posted(sbn: StatusBarNotification, muted: Boolean) {
        scope.launch { handlePosted(sbn, muted) }
    }

    fun removed(sbn: StatusBarNotification) {
        scope.launch { handleRemoved(sbn) }
    }

    suspend fun syncNow() = mutex.withLock {
        val settings = configRepository.latest().settings
        val mode = modes.readMode()
        val now = clock.now()
        val silent = mode.shouldSilence(now)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager != null && context.hasNotificationPolicyAccess()) {
            try {
                applyRule(manager, settings, silent)
            } catch (_: SecurityException) {
            }
        }
        if (!silent || !settings.appAlertsEnabled || !allowed()) clearAlerts()
        scheduleAlarm(mode.nextChange(now)?.toEpochMilli())
    }

    private fun allowed() = context.hasNotificationPolicyAccess() && context.hasNotificationListenerAccess()

    internal suspend fun handlePosted(sbn: StatusBarNotification, muted: Boolean) = mutex.withLock {
        if (!allowed()) return@withLock
        val settings = configRepository.latest().settings
        val quiet = modes.readMode().shouldSilence(clock.now())
        if (!quiet || !settings.appAlertsEnabled) return@withLock
        if (sbn.packageName !in settings.appAlertsPackages || sbn.packageName == context.packageName) return@withLock
        val n = sbn.notification
        val ignored = n.flags and Notification.FLAG_GROUP_SUMMARY != 0 || sbn.isOngoing ||
            n.category == Notification.CATEGORY_TRANSPORT
        if (ignored || !muted) return@withLock
        val isNew = active.getOrPut(sbn.packageName) { mutableSetOf() }.add(sbn.key)
        if (isNew || n.flags and Notification.FLAG_ONLY_ALERT_ONCE == 0) post(sbn)
    }

    internal suspend fun handleRemoved(sbn: StatusBarNotification) = mutex.withLock {
        val keys = active[sbn.packageName] ?: return@withLock
        keys.remove(sbn.key)
        if (keys.isEmpty()) {
            active.remove(sbn.packageName)
            context.getSystemService(NotificationManager::class.java)?.cancel(sbn.packageName, ALERT_ID)
        }
    }

    private fun clearAlerts() {
        active.clear()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications.filter { it.notification.channelId == CHANNEL_ID }.forEach { manager.cancel(it.tag, it.id) }
    }

    private fun applyRule(manager: NotificationManager, settings: AppSettings, silent: Boolean) {
        val rules = manager.getAutomaticZenRules()
        val id = rules.keys.firstOrNull()
        val old = rules[id]
        val enabled = old?.isEnabled ?: true
        val policy = policy(settings)
        val rule = AutomaticZenRule(
            name,
            null,
            ComponentName(context, MainActivity::class.java),
            uri,
            policy,
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            enabled,
        )
        val ruleId = id ?: manager.addAutomaticZenRule(rule)
        if (id != null && (old?.zenPolicy != policy || old.conditionId != uri)) manager.updateAutomaticZenRule(id, rule)
        if (enabled && ruleId != null) {
            val state = if (silent) Condition.STATE_TRUE else Condition.STATE_FALSE
            manager.setAutomaticZenRuleState(ruleId, Condition(uri, name, state))
        }
    }

    private fun policy(s: AppSettings) = ZenPolicy.Builder()
        .allowAlarms(true).allowMedia(true).allowCalls(people(s.callsWho)).allowRepeatCallers(s.repeatCallers)
        .allowMessages(people(s.messagesWho)).allowConversations(ZenPolicy.CONVERSATION_SENDERS_NONE)
        .allowReminders(false).allowEvents(false).allowSystem(false)
        .showInNotificationList(true).showStatusBarIcons(true).build()

    private fun people(who: SoundWho) = when (who) {
        SoundWho.NOBODY -> ZenPolicy.PEOPLE_TYPE_NONE
        SoundWho.FAVORITES -> ZenPolicy.PEOPLE_TYPE_STARRED
        SoundWho.CONTACTS -> ZenPolicy.PEOPLE_TYPE_CONTACTS
        SoundWho.ALL -> ZenPolicy.PEOPLE_TYPE_ANYONE
    }

    private fun post(sbn: StatusBarNotification) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.sound_channel), NotificationManager.IMPORTANCE_HIGH)
            channel.setBypassDnd(true)
            manager.createNotificationChannel(channel)
        }
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(appInfo.label(sbn.packageName) ?: sbn.packageName)
            .setContentText(context.getString(R.string.sound_alert))
            .setAutoCancel(true)
        sbn.notification.contentIntent?.let(builder::setContentIntent)
        try {
            manager.notify(sbn.packageName, ALERT_ID, builder.build())
        } catch (_: SecurityException) {}
    }

    private fun scheduleAlarm(time: Long?) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, BootReceiver::class.java).setAction(BootReceiver.ACTION_QUIET_ALARM)
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (time == null) manager.cancel(pending) else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
    }

    companion object {
        const val CHANNEL_ID = "lockin_app_alerts"
        private const val ALERT_ID = 3001
    }
}

internal fun mutedByQuiet(passes: Boolean, importance: Int) = !passes && importance >= NotificationManager.IMPORTANCE_DEFAULT

@AndroidEntryPoint
class LockInNotificationListener : NotificationListenerService() {
    @Inject lateinit var quiet: AndroidQuietSync

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val ranking = Ranking()
        val known = rankingMap.getRanking(sbn.key, ranking)
        quiet.posted(sbn, known && mutedByQuiet(ranking.matchesInterruptionFilter(), ranking.importance))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap) {
        quiet.removed(sbn)
    }
}
