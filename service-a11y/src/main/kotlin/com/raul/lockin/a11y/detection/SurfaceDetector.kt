package com.raul.lockin.a11y.detection

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.domain.rules.RuleEngine
import com.raul.lockin.core.domain.rules.RuleVersionPolicy
import com.raul.lockin.core.domain.rules.WindowPolicy
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.NodeBounds
import com.raul.lockin.core.model.rules.NodeSnapshot
import com.raul.lockin.core.model.rules.SurfaceDetection
import com.raul.lockin.core.model.rules.WindowBounds
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class WindowSnapshot(
    val packageName: String,
    val className: String?,
    val window: WindowBounds,
    val nodes: List<NodeSnapshot>,
)

interface SurfaceDetectionSource {
    suspend fun detect(service: AccessibilityService, packageName: String): SurfaceDetection?
}

interface PackageVersionProvider {
    fun longVersionCode(packageName: String): Long?
}

@Singleton
class AndroidPackageVersionProvider @Inject constructor(@param:ApplicationContext private val context: Context) : PackageVersionProvider {

    override fun longVersionCode(packageName: String): Long? = try {
        context.packageManager.getPackageInfo(packageName, 0).longVersionCode
    } catch (expected: PackageManager.NameNotFoundException) {
        reportFailure("SurfaceDetector", expected)
        null
    }
}

/**
 * Reads only IDs, classes, bounds and visibility flags. It never calls
 * `getText`, `getContentDescription` or `getHintText`.
 */
@Singleton
class SurfaceDetector @Inject constructor(
    private val rulesSource: SurfaceRulesSource,
    private val versionProvider: PackageVersionProvider,
) : SurfaceDetectionSource {
    private val engine = RuleEngine()

    override suspend fun detect(service: AccessibilityService, packageName: String): SurfaceDetection? {
        val rules = rulesSource.rulesFor(packageName) ?: return null
        if (!RuleVersionPolicy.isUsable(rules, versionProvider.longVersionCode(packageName))) return null
        val snapshot = snapshot(service, rules) ?: return null
        return engine.detect(rules, snapshot.window, snapshot.nodes)
    }

    suspend fun snapshot(service: AccessibilityService, rules: AppSurfaceRules): WindowSnapshot? {
        val windows = try {
            service.windows
        } catch (expected: SecurityException) {
            reportFailure("SurfaceDetector", expected)
            return null
        } catch (expected: IllegalStateException) {
            reportFailure("SurfaceDetector", expected)
            return null
        } ?: return null
        val display = service.resources.displayMetrics.let { WindowBounds(it.widthPixels, it.heightPixels) }
        if (display.width <= 0 || display.height <= 0) return null
        val window = windows.asSequence()
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && (it.isActive || it.isFocused) }
            .firstOrNull { candidate -> isEligible(candidate, display) }
            ?: return null
        val root = window.root ?: return null
        val rect = Rect().also(window::getBoundsInScreen)
        val bounds = WindowBounds(rect.width(), rect.height())
        val ids = rules.surfaces.flatMap { rule ->
            rule.requires.map { it.id } + rule.anyOf.map { it.id } + rule.excludes
        }.distinct()
        val nodes = mutableListOf<NodeSnapshot>()
        ids.forEach { id ->
            val fullId = "${rules.packageName}:id/$id"
            val matches = try {
                root.findAccessibilityNodeInfosByViewId(fullId).orEmpty()
            } catch (expected: IllegalStateException) {
                reportFailure("SurfaceDetector", expected)
                emptyList()
            }
            matches.forEach { node -> nodes += node.toSnapshot(id) }
        }
        return WindowSnapshot(
            packageName = rules.packageName,
            className = root.className?.toString(),
            window = bounds,
            nodes = nodes.distinctBy { it.viewId + it.bounds },
        )
    }

    private fun isEligible(window: AccessibilityWindowInfo, display: WindowBounds): Boolean {
        if (window.isInPictureInPicture()) return false
        val rect = Rect().also(window::getBoundsInScreen)
        return WindowPolicy.isLargeEnough(WindowBounds(rect.width(), rect.height()), display)
    }

    private fun AccessibilityNodeInfo.toSnapshot(id: String): NodeSnapshot {
        val rect = Rect().also(::getBoundsInScreen)
        return NodeSnapshot(
            viewId = viewIdResourceName ?: id,
            className = className?.toString(),
            bounds = NodeBounds(rect.left, rect.top, rect.right, rect.bottom),
            visible = isVisibleToUser,
            selected = isSelected,
        )
    }
}

internal fun AccessibilityWindowInfo.isInPictureInPicture(): Boolean = try {
    isInPictureInPictureMode
} catch (expected: IllegalStateException) {
    reportFailure("SurfaceDetector", expected)
    false
}
