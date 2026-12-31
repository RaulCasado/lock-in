package com.raul.lockin.ui.common

import android.content.Context
import android.content.Intent
import android.provider.Settings

fun openUsageAccessSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
}
