package com.raul.lockin.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.raul.lockin.R

internal enum class MainTab(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    TODAY(R.string.tab_today, Icons.Outlined.DateRange),
    PROGRESS(R.string.tab_progress, Icons.AutoMirrored.Outlined.List),
    SETTINGS(R.string.tab_settings, Icons.Outlined.Settings),
}
