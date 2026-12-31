package com.raul.lockin.core.domain.scroll

import com.raul.lockin.core.model.rules.SurfaceType

fun SurfaceType?.isScrollSurface(): Boolean = this == SurfaceType.REELS || this == SurfaceType.SHORTS

object ScrollApps {
    private val scrollWhole = setOf(
        "com.zhiliaoapp.musically",
        "com.zhiliaoapp.musically.go",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.instagram.barcelona",
    )
    private val scrollPartial = setOf("com.instagram.android", "com.google.android.youtube")

    fun isWhole(packageName: String) = packageName in scrollWhole

    fun isPartial(packageName: String) = packageName in scrollPartial

    fun isScroll(packageName: String) = isWhole(packageName) || isPartial(packageName)
}
