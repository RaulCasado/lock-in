package com.raul.lockin.core.platform.protection

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.permissions.hasWriteSecureSettingsPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** A new process starts cleared, so a service Android did not bind again is never taken as running. */
@Singleton
class AccessibilityHeartbeat @Inject constructor() {
    private val mutableConnected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = mutableConnected.asStateFlow()

    fun onConnected() {
        mutableConnected.value = true
    }

    fun onDisconnected() {
        mutableConnected.value = false
    }
}

interface AccessibilityProbe {
    fun state(): AccessibilityState
}

interface AccessibilityRestarter {
    fun canRestart(): Boolean

    /**
     * Android only rebinds a crashed accessibility service after toggling it off and on
     * in the settings; a service the user disabled is never turned back on.
     */
    suspend fun restart(): Boolean

    fun finishPendingRepair(): Boolean = false
}

@Singleton
class AndroidAccessibilityControl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val heartbeat: AccessibilityHeartbeat,
) : AccessibilityProbe,
    AccessibilityRestarter {

    private val component = ComponentName(context.packageName, SERVICE_CLASS)
    private val prefs = context.getSharedPreferences(REPAIR_PREFS, Context.MODE_PRIVATE)

    override fun state(): AccessibilityState = AccessibilityState.of(enabledInSettings(), heartbeat.connected.value)

    override fun canRestart(): Boolean = context.hasWriteSecureSettingsPermission()

    override suspend fun restart(): Boolean {
        if (!canRestart()) return false
        val entries = entries()
        if (entries.none(::isOurs)) return false
        if (!prefs.edit().putBoolean(REPAIR_PENDING, true).commit()) return false
        if (!write(entries.filterNot(::isOurs))) {
            prefs.edit().remove(REPAIR_PENDING).commit()
            return false
        }
        try {
            // Android's content observer can miss both values written at once, leaving the service marked crashed.
            delay(TOGGLE_GAP_MS)
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { completeRepair() }
            throw cancelled
        }
        return completeRepair()
    }

    override fun finishPendingRepair(): Boolean {
        if (!canRestart() || !prefs.getBoolean(REPAIR_PENDING, false)) return false
        return completeRepair()
    }

    private fun completeRepair(): Boolean {
        val entries = entries()
        val restored = if (entries.any(::isOurs)) entries else entries + component.flattenToString()
        if (!write(restored) || !putInt(Settings.Secure.ACCESSIBILITY_ENABLED, 1)) return false
        prefs.edit().remove(REPAIR_PENDING).commit()
        return true
    }

    private fun enabledInSettings(): Boolean = entries().any(::isOurs)

    private fun entries(): List<String> = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty().split(':').filter { it.isNotBlank() }

    private fun isOurs(entry: String): Boolean = ComponentName.unflattenFromString(entry) == component

    private fun write(entries: List<String>): Boolean = try {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            entries.joinToString(":"),
        )
    } catch (expected: SecurityException) {
        reportFailure("AccessibilityControl", expected)
        false
    }

    private fun putInt(name: String, value: Int): Boolean = try {
        Settings.Secure.putInt(context.contentResolver, name, value)
    } catch (expected: SecurityException) {
        reportFailure("AccessibilityControl", expected)
        false
    }

    companion object {
        const val SERVICE_CLASS = "com.raul.lockin.a11y.LockInAccessibilityService"
        const val TOGGLE_GAP_MS = 1_500L
        private const val REPAIR_PREFS = "lockin_accessibility"
        private const val REPAIR_PENDING = "repair_pending"
    }
}
