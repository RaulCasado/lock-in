package com.raul.lockin.a11y.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.raul.lockin.a11y.R
import kotlin.math.abs
import kotlinx.coroutines.launch

private const val WHEEL_VISIBLE_ROWS = 5
private const val COMPACT_WHEEL_ROWS = 3
private const val LARGE_FONT_SCALE = 1.5f
private val MIN_ROW_HEIGHT = 64.dp
private val ROW_EXTRA_HEIGHT = 20.dp
private val NUMBER_MIN_WIDTH = 64.dp
private val UNIT_GAP = 10.dp

@Composable
internal fun MinuteWheel(
    initial: Int,
    max: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (initial - 1).coerceIn(0, max - 1))
    val fling = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val selected by remember { derivedStateOf { centredIndex(state) ?: (initial - 1) } }
    LaunchedEffect(Unit) {
        var first = true
        snapshotFlow { selected }.collect { index ->
            onSelected(index + 1)
            if (!first) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            first = false
        }
    }
    val description = stringResource(R.string.pause_wheel_description)
    val stateText = pluralStringResource(R.plurals.pause_wheel_state, selected + 1, selected + 1)
    val moreLabel = stringResource(R.string.pause_wheel_more)
    val lessLabel = stringResource(R.string.pause_wheel_less)
    val unit = stringResource(R.string.pause_minutes_unit)
    val density = LocalDensity.current
    val visibleRows = if (density.fontScale >= LARGE_FONT_SCALE) COMPACT_WHEEL_ROWS else WHEEL_VISIBLE_ROWS
    val desiredRow = with(density) { MaterialTheme.typography.displaySmall.lineHeight.toDp() } + ROW_EXTRA_HEIGHT
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val row: Dp = min(maxOf(MIN_ROW_HEIGHT, desiredRow), maxHeight / visibleRows)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(row * visibleRows),
            contentAlignment = Alignment.Center,
        ) {
            LazyColumn(
                state = state,
                flingBehavior = fling,
                contentPadding = PaddingValues(vertical = row * ((visibleRows - 1) / 2)),
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = description
                        stateDescription = stateText
                        customActions = listOf(
                            CustomAccessibilityAction(moreLabel) {
                                scope.launch { state.animateScrollToItem((selected + 1).coerceAtMost(max - 1)) }
                                true
                            },
                            CustomAccessibilityAction(lessLabel) {
                                scope.launch { state.animateScrollToItem((selected - 1).coerceAtLeast(0)) }
                                true
                            },
                        )
                    },
            ) {
                items(count = max) { index ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(row)
                            .clickable { scope.launch { state.animateScrollToItem(index) } }
                            .graphicsLayer {
                                val distance = distanceFromCentre(state, index, row.toPx())
                                alpha = (1f - distance * 0.38f).coerceIn(0.18f, 1f)
                                val scale = (1f - distance * 0.12f).coerceIn(0.76f, 1f)
                                scaleX = scale
                                scaleY = scale
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Light,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = NUMBER_MIN_WIDTH),
                        )
                        Spacer(Modifier.width(UNIT_GAP))
                        Text(
                            text = unit,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun centredIndex(state: LazyListState): Int? {
    val info = state.layoutInfo
    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - centre) }?.index
}

private fun distanceFromCentre(state: LazyListState, index: Int, rowPx: Float): Float {
    val info = state.layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return 2f
    val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    return abs(item.offset + item.size / 2f - centre) / rowPx
}
