package com.raul.lockin.core.platform.protection

import android.Manifest
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.model.protection.ExitCause
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccessibilityControlTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val heartbeat = AccessibilityHeartbeat()
    private val control = AndroidAccessibilityControl(context, heartbeat)
    private val ours get() = "${context.packageName}/${AndroidAccessibilityControl.SERVICE_CLASS}"

    /** A stored list with another service in the short form, then ours. */
    private val other = "com.example.launcher/.ExampleAccessibilityService"

    @Before
    fun clearMark() {
        prefs().edit().clear().commit()
    }

    @Test
    fun `restart turns ours off and on again and keeps the other services`() = runTest {
        grantWriteSecureSettings()
        setList("$other:$ours")
        val writes = recordWrites()

        assertThat(control.restart()).isTrue()

        // Off first, then on: two writes, so Android sees two changes and forgets the crash.
        assertThat(writes).containsExactly(other, "$other:$ours").inOrder()
        assertThat(Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)).isEqualTo(1)
        assertThat(control.state()).isEqualTo(AccessibilityState.STOPPED) // until the service connects
        heartbeat.onConnected()
        assertThat(control.state()).isEqualTo(AccessibilityState.RUNNING)
    }

    @Test
    fun `restart never turns on a service the user turned off`() = runTest {
        grantWriteSecureSettings()
        setList(other)

        assertThat(control.restart()).isFalse()
        assertThat(list()).isEqualTo(other)
    }

    @Test
    fun `restart needs the permission to write secure settings`() = runTest {
        setList(ours)

        assertThat(control.canRestart()).isFalse()
        assertThat(control.restart()).isFalse()
        assertThat(list()).isEqualTo(ours)
    }

    @Test
    fun `restart writes the pending mark before removing our service`() = runTest {
        grantWriteSecureSettings()
        setList("$other:$ours")
        val markWhenRemoved = mutableListOf<Boolean>()
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            false,
            object : android.database.ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    if (list() == other) markWhenRemoved += mark()
                }
            },
        )

        val job = backgroundScope.launch { control.restart() }
        runCurrent()

        assertThat(markWhenRemoved).containsExactly(true)
        assertThat(mark()).isTrue()
        job.cancel()
    }

    @Test
    fun `restart rereads the list before putting the service back`() = runTest {
        grantWriteSecureSettings()
        setList("$other:$ours")
        val third = "com.example.notes/.NotesAccessibilityService"

        val job = backgroundScope.launch { control.restart() }
        runCurrent()
        setList("$other:$third")
        advanceTimeBy(AndroidAccessibilityControl.TOGGLE_GAP_MS)
        runCurrent()

        assertThat(list()).isEqualTo("$other:$third:$ours")
        assertThat(job.isActive).isFalse()
    }

    @Test
    fun `cancelling the coroutine still puts our service back and clears the mark`() = runTest {
        grantWriteSecureSettings()
        setList("$other:$ours")

        val job = launch { control.restart() }
        runCurrent()
        assertThat(list()).isEqualTo(other)
        job.cancelAndJoin()
        runCurrent()

        assertThat(list()).isEqualTo("$other:$ours")
        assertThat(mark()).isFalse()
        assertThat(Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)).isEqualTo(1)
    }

    @Test
    fun `without permission restart touches neither the list nor the mark`() = runTest {
        setList(ours)
        prefs().edit().putBoolean("repair_pending", true).commit()

        assertThat(control.restart()).isFalse()

        assertThat(list()).isEqualTo(ours)
        assertThat(mark()).isTrue()
    }

    @Test
    fun `the pending mark is still there when the service is put back`() {
        grantWriteSecureSettings()
        setList(other)
        prefs().edit().putBoolean("repair_pending", true).commit()
        val markWhenRestored = mutableListOf<Boolean>()
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
            false,
            object : android.database.ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    if (list()?.contains(ours) == true) markWhenRestored += mark()
                }
            },
        )

        assertThat(control.finishPendingRepair()).isTrue()

        assertThat(markWhenRestored).containsExactly(true)
        assertThat(mark()).isFalse()
    }

    @Test
    fun `finishPendingRepair puts our service back after a process death and clears the mark`() {
        grantWriteSecureSettings()
        setList(other)
        prefs().edit().putBoolean("repair_pending", true).commit()

        val restarted = AndroidAccessibilityControl(context, heartbeat)

        assertThat(restarted.finishPendingRepair()).isTrue()
        assertThat(list()).isEqualTo("$other:$ours")
        assertThat(mark()).isFalse()
        assertThat(Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)).isEqualTo(1)
        assertThat(restarted.finishPendingRepair()).isFalse()
    }

    @Test
    fun `finishPendingRepair keeps other services added meanwhile`() {
        grantWriteSecureSettings()
        val added = "com.example.notes/.NotesAccessibilityService"
        setList("$other:$added")
        prefs().edit().putBoolean("repair_pending", true).commit()

        assertThat(control.finishPendingRepair()).isTrue()

        assertThat(list()).isEqualTo("$other:$added:$ours")
    }

    @Test
    fun `a service turned off by hand without a mark is never put back`() {
        grantWriteSecureSettings()
        setList(other)

        assertThat(control.finishPendingRepair()).isFalse()

        assertThat(list()).isEqualTo(other)
        assertThat(mark()).isFalse()
    }

    @Test
    fun `finishPendingRepair without permission touches nothing and keeps the mark`() {
        setList(other)
        prefs().edit().putBoolean("repair_pending", true).commit()

        val restarted = AndroidAccessibilityControl(context, heartbeat)

        assertThat(restarted.finishPendingRepair()).isFalse()
        assertThat(list()).isEqualTo(other)
        assertThat(mark()).isTrue()
    }

    @Test
    fun `HyperOS cleaners are reported as a system cleanup`() {
        // reason=13 (OTHER KILLS BY SYSTEM) description=OneKeyClean.
        assertThat(ExitCauses.classify(ApplicationExitInfo.REASON_OTHER, "OneKeyClean")).isEqualTo(ExitCause.SYSTEM_CLEANUP)
        assertThat(ExitCauses.classify(ApplicationExitInfo.REASON_OTHER, "camera boost")).isEqualTo(ExitCause.SYSTEM_CLEANUP)
        assertThat(ExitCauses.classify(ApplicationExitInfo.REASON_OTHER, null)).isEqualTo(ExitCause.OTHER)
        assertThat(ExitCauses.classify(ApplicationExitInfo.REASON_PACKAGE_UPDATED, "stop due to installPackageLI"))
            .isEqualTo(ExitCause.APP_UPDATE)
        assertThat(ExitCauses.classify(ApplicationExitInfo.REASON_LOW_MEMORY, null)).isEqualTo(ExitCause.LOW_MEMORY)
        assertThat(ExitCauses.classify(ApplicationExitInfo.REASON_CRASH, null)).isEqualTo(ExitCause.CRASH)
    }

    private fun grantWriteSecureSettings() {
        shadowOf(context).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
    }

    private fun setList(value: String) {
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, value)
    }

    private fun list(): String? = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)

    private fun prefs() = context.getSharedPreferences("lockin_accessibility", Context.MODE_PRIVATE)

    private fun mark(): Boolean = prefs().getBoolean("repair_pending", false)

    private fun recordWrites(): MutableList<String> {
        val writes = mutableListOf<String>()
        val uri = Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        context.contentResolver.registerContentObserver(
            uri,
            false,
            object : android.database.ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    list()?.let(writes::add)
                }
            },
        )
        return writes
    }
}
