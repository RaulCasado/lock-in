package com.raul.lockin.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.raul.lockin.quiet.QuietSync
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Boot / package update / user unlock trigger. It only enqueues a one-shot
 * WorkManager job; no measurement work runs directly in the receiver.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var importScheduler: UsageImportScheduler

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    lateinit var quiet: QuietSync

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_USER_UNLOCKED,
            -> {
                importScheduler.schedulePeriodic()
                importScheduler.enqueueNow()
                reminderScheduler.schedulePeriodic()
                quiet.sync()
            }

            ACTION_QUIET_ALARM -> {
                val pending: PendingResult? = goAsync()
                quiet.sync { pending?.finish() }
            }
        }
    }

    companion object {
        const val ACTION_QUIET_ALARM = "com.raul.lockin.action.QUIET_ALARM"
    }
}
