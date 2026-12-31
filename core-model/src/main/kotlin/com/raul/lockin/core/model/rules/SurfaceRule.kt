package com.raul.lockin.core.model.rules

import java.time.LocalDate

enum class SurfaceType {
    REELS,
    STORIES,
    SHORTS,
}

enum class FallbackMode {
    OFF,
    SURFACES,
    WHOLE_APP,
}

data class NodeSpec(
    val id: String,
    val minHeightRatio: Double = 0.0,
    val minWidthRatio: Double = 0.0,
    val selected: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(minHeightRatio in 0.0..1.0) { "minHeightRatio must be in 0..1" }
        require(minWidthRatio in 0.0..1.0) { "minWidthRatio must be in 0..1" }
    }
}

data class SurfaceRule(
    val type: SurfaceType,
    val requires: List<NodeSpec>,
    val anyOf: List<NodeSpec> = emptyList(),
    val excludes: List<String> = emptyList(),
)

/** [verifiedVersionCode] is verification metadata; an unknown version must be handled conservatively. */
data class AppSurfaceRules(
    val packageName: String,
    val version: Int = 1,
    val verifiedOn: LocalDate? = null,
    val verifiedVersionCode: Long? = null,
    val fallback: FallbackMode = FallbackMode.SURFACES,
    val surfaces: List<SurfaceRule> = emptyList(),
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(version > 0) { "version must be > 0" }
    }
}
