package com.raul.lockin.core.platform.permissions

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import androidx.core.app.NotificationManagerCompat
import com.raul.lockin.core.platform.log.reportFailure

internal fun Context.hasUsageAccess(): Boolean {
    val appOps = getSystemService(AppOpsManager::class.java) ?: return false
    return try {
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName,
        ) == AppOpsManager.MODE_ALLOWED
    } catch (expected: SecurityException) {
        reportFailure("PermissionChecks", expected)
        false
    }
}

internal fun Context.hasWriteSecureSettingsPermission(): Boolean =
    checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

fun Context.hasNotificationPolicyAccess(): Boolean =
    getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

fun Context.hasNotificationListenerAccess(): Boolean = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
