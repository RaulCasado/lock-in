package com.raul.lockin.data

import android.content.Context
import android.provider.Settings
import com.raul.lockin.core.domain.time.Clock
import java.time.Instant
import java.time.ZoneId

class AndroidClock(private val context: Context) : Clock {
    override fun now(): Instant = Instant.now()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
    override fun isAutomatic(): Boolean = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 0) == 1 &&
        Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 0) == 1
}
