package com.raul.lockin.core.designsystem.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.core.designsystem.motion.rememberBarReveal
import com.raul.lockin.core.designsystem.theme.LockInTheme

data class BarChartBar(
    val label: String,
    val valueLabel: String,
    val fraction: Float,
    val hasData: Boolean,
    val isToday: Boolean = false,
    val description: String = "$label, $valueLabel",
    val selectedLabel: String = description,
)

@Composable
fun BarChart(
    bars: List<BarChartBar>,
    baselineFraction: Float? = null,
    baselineLabel: String? = null,
    summary: String,
    modifier: Modifier = Modifier,
) {
    val baselineColor = LockInTheme.colors.chart2
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val content = MaterialTheme.colorScheme.onSurface
    var selectedIndex by rememberSaveable(bars.size) { mutableIntStateOf(-1) }
    val reveal by rememberBarReveal(hasData = bars.any { it.hasData })
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val selected = bars.getOrNull(selectedIndex)
        Crossfade(
            targetState = selected,
            animationSpec = Motion.fade(),
            label = "selectedBar",
        ) { bar ->
            if (bar != null) {
                Text(bar.selectedLabel, style = MaterialTheme.typography.bodyMedium, color = content)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .semantics { contentDescription = summary }
                .drawBehind {
                    if (baselineFraction != null) {
                        val y = size.height * (1f - baselineFraction.coerceIn(0f, 1f))
                        drawLine(
                            color = baselineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                        )
                    }
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEachIndexed { index, bar ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics { contentDescription = bar.description }
                            .clickable(role = Role.Button) { selectedIndex = index },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        val fraction = if (bar.hasData) bar.fraction.coerceIn(0f, 1f) * reveal else 0.02f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction)
                                .testTag("bar_${bar.label}")
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(MaterialTheme.colorScheme.barColor(bar.hasData, bar.isToday)),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            bars.forEach { bar ->
                Text(
                    text = bar.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        if (baselineFraction != null && baselineLabel != null) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .height(2.dp)
                        .weight(0.15f)
                        .background(baselineColor),
                )
                Text(
                    text = baselineLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
        }
    }
}

internal fun ColorScheme.barColor(hasData: Boolean, isToday: Boolean = false) = when {
    !hasData -> surfaceContainerHighest
    isToday -> secondary
    else -> primary
}
