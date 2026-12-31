package com.raul.lockin.a11y.foreground

import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import com.raul.lockin.core.model.config.IgnoredPackages
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class A11ySignal(
    val eventType: Int,
    val packageName: String?,
    val className: String?,
    val windowId: Int,
)

data class ForegroundApp(val packageName: String, val className: String?)

enum class ForegroundFilter {
    /** Own overlay, SystemUI or IME: ignore without touching the current state. */
    TRANSIENT,

    /** Launcher, dialer, phone, alarm, settings: hide the overlay and clear state. */
    NON_INTERRUPTIBLE,

    /** Regular app; the coordinator decides whether it is configured. */
    ALLOWED,
}

interface PackageClassifier {
    fun classify(packageName: String): ForegroundFilter
}

@Singleton
class Prefilters @Inject constructor(@param:ApplicationContext private val context: Context) : PackageClassifier {
    private val launcherPackages: Set<String> by lazy {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName?.let(::setOf).orEmpty()
    }

    private val inputMethodPackages: Set<String> by lazy {
        val manager = context.getSystemService(InputMethodManager::class.java)
        manager?.enabledInputMethodList?.map { it.packageName }?.toSet().orEmpty()
    }

    override fun classify(packageName: String): ForegroundFilter = when {
        packageName == context.packageName || packageName == "com.raul.lockin" -> ForegroundFilter.TRANSIENT
        packageName == "com.android.systemui" || packageName in inputMethodPackages -> ForegroundFilter.TRANSIENT
        packageName in launcherPackages -> ForegroundFilter.NON_INTERRUPTIBLE
        packageName in NON_INTERRUPTIBLE_PACKAGES -> ForegroundFilter.NON_INTERRUPTIBLE
        NON_INTERRUPTIBLE_PREFIXES.any { packageName.startsWith(it) } -> ForegroundFilter.NON_INTERRUPTIBLE
        packageName in IgnoredPackages.defaults -> ForegroundFilter.NON_INTERRUPTIBLE
        packageName == "android" -> ForegroundFilter.NON_INTERRUPTIBLE
        else -> ForegroundFilter.ALLOWED
    }

    fun isIgnored(packageName: String): Boolean = classify(packageName) != ForegroundFilter.ALLOWED

    private companion object {
        val NON_INTERRUPTIBLE_PACKAGES = setOf(
            "com.android.settings",
            "com.google.android.dialer",
            "com.android.dialer",
            "com.android.incallui",
            "com.google.android.incallui",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.deskclock",
            "com.google.android.deskclock",
            "com.android.alarmclock",
            "com.google.android.apps.deskclock",
            "com.android.emergency",
            "com.google.android.apps.safetyhub",
        )
        val NON_INTERRUPTIBLE_PREFIXES = listOf(
            "com.android.dialer",
            "com.google.android.dialer",
            "com.android.incallui",
            "com.android.deskclock",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
        )
    }
}
