package com.raul.lockin.work

import android.content.Intent
import android.content.IntentFilter

/** Actions that request a fresh UsageStats import. */
object ImportTriggers {
    private val actions = listOf(Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT)

    fun intentFilter(): IntentFilter = IntentFilter().apply {
        actions.forEach(::addAction)
    }

    fun shouldEnqueue(action: String?): Boolean = action in actions
}
