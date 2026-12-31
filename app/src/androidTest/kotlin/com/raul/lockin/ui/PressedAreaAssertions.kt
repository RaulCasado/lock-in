package com.raul.lockin.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertWithMessage

private val MinimumGap = 8.dp

/** The pressed highlight fills the bounds of the clickable node, so its text has to sit well inside them. */
internal fun ComposeTestRule.assertPressedAreasClearTheirText() {
    val gap = with(density) { MinimumGap.toPx() }
    val areas = onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    val texts = areas.flatMap { area -> area.textNodes().map { area to it } }
    assertWithMessage("clickable areas with text").that(texts).isNotEmpty()
    texts.forEach { (area, text) ->
        val label = text.config[SemanticsProperties.Text].joinToString()
        if (text.id == area.id) {
            // A clickable Text is a single node: only the room left around its letters can be measured.
            assertWithMessage("side gaps of «$label»")
                .that((area.size.width - text.layoutWidth()) / 2f)
                .isAtLeast(gap)
        } else {
            val start = text.positionInRoot.x - area.positionInRoot.x
            assertWithMessage("start gap of «$label»").that(start).isAtLeast(gap)
            assertWithMessage("end gap of «$label»")
                .that(area.size.width - start - text.size.width)
                .isAtLeast(gap)
        }
    }
}

private fun SemanticsNode.textNodes(): List<SemanticsNode> =
    listOfNotNull(takeIf { it.config.getOrNull(SemanticsProperties.Text) != null }) + children.flatMap { it.textNodes() }

private fun SemanticsNode.layoutWidth(): Int {
    val results = mutableListOf<TextLayoutResult>()
    config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    return results.single().size.width
}
