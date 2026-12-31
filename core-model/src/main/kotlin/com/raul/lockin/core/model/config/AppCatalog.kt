package com.raul.lockin.core.model.config

object LeisureApps {
    val defaultPackages: List<String> = listOf(
        "com.zhiliaoapp.musically",
        "com.zhiliaoapp.musically.go",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.instagram.android",
        "com.reddit.frontpage",
        "com.instagram.barcelona",
    )

    private val labels = mapOf(
        "com.zhiliaoapp.musically" to "TikTok",
        "com.zhiliaoapp.musically.go" to "TikTok Go",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.twitter.android" to "X",
        "com.instagram.android" to "Instagram",
        "com.reddit.frontpage" to "Reddit",
        "com.instagram.barcelona" to "Threads",
    )

    fun labelFor(packageName: String): String? = labels[packageName]

    fun migrate(stored: List<String>): List<String> = (stored + defaultPackages).distinct()
}

/**
 * What never counts as screen time, matching Digital Wellbeing, which leaves its own time out.
 * Settings counts; Lock In itself stops counting once it is declared as a home app.
 */
object ScreenTimeRules {
    private val systemPackages: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.google.android.apps.wellbeing",
    )

    /** No fixed list can know every launcher installed on the phone. */
    fun excludedPackages(homePackages: Set<String>): Set<String> = systemPackages + homePackages
}

/** Packages Lock In never interrupts with a pause; screen time still follows [ScreenTimeRules]. */
object IgnoredPackages {
    val defaults: List<String> = listOf(
        "android",
        "com.android.systemui",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.raul.lockin",
        "com.raul.lockin.test",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.settings",
    )
}

object HomeApps {
    const val CAMERA = "camera"
    const val MAX_APPS = 6
}
