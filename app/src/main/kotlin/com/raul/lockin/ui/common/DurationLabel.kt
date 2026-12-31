package com.raul.lockin.ui.common

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import com.raul.lockin.R

internal fun Resources.durationText(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> getString(R.string.duration_min, rest)
        rest == 0 -> getString(R.string.duration_h, hours)
        else -> getString(R.string.duration_hm, hours, rest)
    }
}

@Composable
internal fun durationLabel(minutes: Int): String = LocalResources.current.durationText(minutes)
