package com.raul.lockin.a11y.rules

import android.content.Context
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.FallbackMode
import com.raul.lockin.core.model.rules.NodeSpec
import com.raul.lockin.core.model.rules.SurfaceRule
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

interface SurfaceRulesSource {
    suspend fun rulesFor(packageName: String): AppSurfaceRules?
    suspend fun all(): List<AppSurfaceRules>
}

@Serializable
internal data class RuleSetDto(val version: Int = 1, val rules: List<AppRuleDto> = emptyList())

@Serializable
internal data class AppRuleDto(
    val packageName: String,
    val verifiedOn: String? = null,
    val verifiedVersionCode: Long? = null,
    val fallback: String = "SURFACES",
    val surfaces: List<SurfaceRuleDto> = emptyList(),
)

@Serializable
internal data class SurfaceRuleDto(
    val type: String,
    val requires: List<NodeSpecDto> = emptyList(),
    val anyOf: List<NodeSpecDto> = emptyList(),
    val excludes: List<String> = emptyList(),
)

@Serializable
internal data class NodeSpecDto(
    val id: String,
    val minHeightRatio: Double = 0.0,
    val minWidthRatio: Double = 0.0,
    val selected: Boolean = false,
)

@Singleton
class AssetRuleRepository @Inject constructor(@param:ApplicationContext private val context: Context) : SurfaceRulesSource {

    private val assetRules: List<AppSurfaceRules> by lazy {
        runCatching { parse(context.assets.open(ASSET).bufferedReader().use { it.readText() }) }
            .onFailure { reportFailure("AssetRuleRepository", it) }
            .getOrDefault(emptyList())
    }

    override suspend fun rulesFor(packageName: String): AppSurfaceRules? = assetRules.firstOrNull { it.packageName == packageName }

    override suspend fun all(): List<AppSurfaceRules> = assetRules

    internal fun parse(raw: String): List<AppSurfaceRules> = parseSurfaceRules(raw)

    private companion object {
        const val ASSET = "surface_rules.json"
    }
}

private val rulesJson = Json { ignoreUnknownKeys = true }

internal fun parseSurfaceRules(raw: String): List<AppSurfaceRules> {
    val envelope = rulesJson.decodeFromString<RuleSetDto>(raw)
    return envelope.rules.mapNotNull { rule ->
        try {
            AppSurfaceRules(
                packageName = rule.packageName,
                version = envelope.version,
                verifiedOn = rule.verifiedOn?.let { LocalDate.parse(it) },
                verifiedVersionCode = rule.verifiedVersionCode,
                fallback = FallbackMode.entries.firstOrNull { it.name == rule.fallback } ?: FallbackMode.SURFACES,
                surfaces = rule.surfaces.mapNotNull { surface ->
                    val type = SurfaceType.entries.firstOrNull { it.name == surface.type } ?: return@mapNotNull null
                    try {
                        SurfaceRule(
                            type = type,
                            requires = surface.requires.map { NodeSpec(it.id, it.minHeightRatio, it.minWidthRatio, it.selected) },
                            anyOf = surface.anyOf.map { NodeSpec(it.id, it.minHeightRatio, it.minWidthRatio, it.selected) },
                            excludes = surface.excludes,
                        )
                    } catch (expected: IllegalArgumentException) {
                        reportFailure("AssetRuleRepository", expected)
                        null
                    }
                },
            )
        } catch (expected: IllegalArgumentException) {
            reportFailure("AssetRuleRepository", expected)
            null
        } catch (expected: DateTimeParseException) {
            reportFailure("AssetRuleRepository", expected)
            null
        }
    }
}
