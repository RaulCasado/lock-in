package com.raul.lockin.core.platform.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface AppInfoProvider {
    fun label(packageName: String): String?
    fun homePackages(): Set<String>
}

@Singleton
class AndroidAppInfoProvider @Inject constructor(@param:ApplicationContext private val context: Context) : AppInfoProvider {

    private val packageManager: PackageManager get() = context.packageManager

    override fun label(packageName: String): String? = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (expected: PackageManager.NameNotFoundException) {
        reportFailure("AppInfoProvider", expected)
        null
    }

    override fun homePackages(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        // Settings declares a fallback home with negative priority; it is not a launcher.
        return packageManager.queryIntentActivities(home, 0)
            .filter { it.priority >= 0 }
            .mapTo(mutableSetOf()) { it.activityInfo.packageName }
    }
}
