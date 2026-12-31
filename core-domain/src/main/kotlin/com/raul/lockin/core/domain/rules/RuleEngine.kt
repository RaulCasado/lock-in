package com.raul.lockin.core.domain.rules

import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.NodeSnapshot
import com.raul.lockin.core.model.rules.NodeSpec
import com.raul.lockin.core.model.rules.SurfaceDetection
import com.raul.lockin.core.model.rules.SurfaceRule
import com.raul.lockin.core.model.rules.WindowBounds

/** Evaluates snapshots of view IDs, bounds and flags only; never reads text or titles. */
class RuleEngine {

    fun detect(rules: AppSurfaceRules, window: WindowBounds, nodes: List<NodeSnapshot>): SurfaceDetection? {
        if (window.width <= 0 || window.height <= 0) return null
        val match = rules.surfaces.firstOrNull { rule ->
            !rule.excluded(nodes) && rule.matches(window, nodes)
        } ?: return null
        return SurfaceDetection(match.type, confidence = if (match.anyOf.isEmpty()) 0.95 else 0.9)
    }

    private fun SurfaceRule.matches(window: WindowBounds, nodes: List<NodeSnapshot>): Boolean {
        if (!requires.all { hit(it, window, nodes) }) return false
        return anyOf.isEmpty() || anyOf.any { hit(it, window, nodes) }
    }

    private fun SurfaceRule.excluded(nodes: List<NodeSnapshot>): Boolean = excludes.any { id -> nodes.any { it.matches(id) && it.visible } }

    private fun hit(spec: NodeSpec, window: WindowBounds, nodes: List<NodeSnapshot>): Boolean =
        nodes.any { node -> hit(spec, window, node) }

    private fun hit(spec: NodeSpec, window: WindowBounds, node: NodeSnapshot): Boolean {
        if (!node.visible || !node.matches(spec.id)) return false
        if (spec.selected && !node.selected) return false
        if (node.bounds.width <= 0 || node.bounds.height <= 0) return false
        if (node.bounds.height < window.height * spec.minHeightRatio) return false
        if (node.bounds.width < window.width * spec.minWidthRatio) return false
        return true
    }
}
