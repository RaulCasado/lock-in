package com.raul.lockin.core.platform.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import android.os.UserManager
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.permissions.hasUsageAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

interface UsageEventReader {
    fun isPermissionGranted(): Boolean
    fun isUserUnlocked(): Boolean
    fun isScreenInteractive(): Boolean
    fun readEvents(begin: Instant, end: Instant): List<UsageEvent>
}

@Singleton
class AndroidUsageEventReader @Inject constructor(@param:ApplicationContext private val context: Context) : UsageEventReader {

    private val usageStats: UsageStatsManager? = context.getSystemService(UsageStatsManager::class.java)
    private val userManager: UserManager? = context.getSystemService(UserManager::class.java)
    private val powerManager: PowerManager? = context.getSystemService(PowerManager::class.java)

    override fun isPermissionGranted(): Boolean = context.hasUsageAccess()

    override fun isUserUnlocked(): Boolean = userManager?.isUserUnlocked ?: true

    override fun isScreenInteractive(): Boolean = powerManager?.isInteractive ?: false

    override fun readEvents(begin: Instant, end: Instant): List<UsageEvent> {
        if (!end.isAfter(begin) || !isPermissionGranted() || !isUserUnlocked()) return emptyList()
        val manager = usageStats ?: return emptyList()
        val raw = try {
            manager.queryEvents(begin.toEpochMilli(), end.toEpochMilli())
        } catch (expected: SecurityException) {
            reportFailure("UsageEventReader", expected)
            return emptyList()
        } ?: return emptyList()

        val result = ArrayList<UsageEvent>()
        val event = UsageEvents.Event()
        while (raw.hasNextEvent()) {
            raw.getNextEvent(event)
            val type = UsageEventType.fromPlatformValue(event.eventType) ?: continue
            val packageName = event.packageName?.takeIf { it.isNotBlank() } ?: ANDROID_PACKAGE
            result += UsageEvent(
                packageName = packageName,
                eventType = type,
                timestamp = Instant.ofEpochMilli(event.timeStamp),
                className = event.className,
            )
        }
        return result
    }

    private companion object {
        const val ANDROID_PACKAGE = "android"
    }
}
