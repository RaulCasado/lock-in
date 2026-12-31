package com.raul.lockin.core.model.config

object DefaultApps {
    private const val X_PACKAGE = "com.twitter.android"

    val all: List<AppConfig> = listOf(
        app("com.zhiliaoapp.musically", "TikTok", BlockMode.WHOLE_APP),
        app("com.zhiliaoapp.musically.go", "TikTok Go", BlockMode.WHOLE_APP),
        app("com.instagram.android", "Instagram", BlockMode.SURFACE),
        app("com.google.android.youtube", "YouTube", BlockMode.SURFACE),
        app(X_PACKAGE, "X", BlockMode.WHOLE_APP),
        app("com.reddit.frontpage", "Reddit", BlockMode.WHOLE_APP),
        app("com.instagram.barcelona", "Threads", BlockMode.WHOLE_APP),
    )

    fun forPackage(packageName: String): AppConfig? = all.firstOrNull { it.packageName == packageName }

    fun withCatalogue(stored: List<AppConfig>): List<AppConfig> {
        val migrated = stored
            .map { app -> if (app.packageName == X_PACKAGE && app.blockMode == BlockMode.SURFACE) app.wholeApp() else app }
            .distinctBy { it.packageName }
        val known = migrated.mapTo(HashSet()) { it.packageName }
        return migrated + all.filter { it.packageName !in known }
    }

    /** X's video-only mode never matched a real screen, so it never paused. */
    private fun AppConfig.wholeApp() = copy(blockMode = BlockMode.WHOLE_APP, fallbackBlockWholeApp = true)

    private fun app(packageName: String, label: String, mode: BlockMode): AppConfig = AppConfig(
        packageName = packageName,
        label = label,
        enabled = false,
        pauseEnabled = true,
        pauseSeconds = 10,
        dailyBudgetMinutes = null,
        blockMode = mode,
        fallbackBlockWholeApp = mode == BlockMode.WHOLE_APP,
        disabledSurfaces = emptyList(),
    )
}
