package com.raul.lockin.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.motion.rememberBarReveal

@Composable
internal fun PauseOutcomesBlock(outcomes: PauseOutcomesUi, modifier: Modifier = Modifier) {
    val content = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val body = MaterialTheme.typography.bodyMedium
    val bodyLarge = MaterialTheme.typography.bodyLarge
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockTitle(R.string.progress_pauses_title)
        if (outcomes.pauses == 0) {
            EmptyBlockText(R.string.progress_pauses_empty)
            return@Column
        }
        Text(
            pluralStringResource(R.plurals.progress_pauses_closed, outcomes.pauses, outcomes.closed, outcomes.pauses),
            style = bodyLarge,
            color = content,
        )
        PauseStackedBar(outcomes.closed, outcomes.pauses)
        if (outcomes.left > 0) {
            Text(
                pluralStringResource(R.plurals.progress_pauses_left, outcomes.left, outcomes.left),
                style = body,
                color = muted,
            )
        }
        if (outcomes.reopenedSoon > 0) {
            Text(
                pluralStringResource(R.plurals.progress_pauses_reopened, outcomes.reopenedSoon, outcomes.reopenedSoon),
                style = body,
                color = muted,
            )
        }
        outcomes.apps.forEach { app ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(app.label, Modifier.weight(1f), style = body, color = content)
                Text(stringResource(R.string.progress_pauses_app_row, app.closed, app.pauses), style = body, color = muted)
            }
        }
    }
}

@Composable
private fun PauseStackedBar(closed: Int, total: Int, modifier: Modifier = Modifier) {
    val closedWeight = closed.coerceIn(0, total).toFloat()
    val restWeight = (total - closed).coerceAtLeast(0).toFloat()
    val reveal by rememberBarReveal(hasData = total > 0)
    Row(
        modifier.fillMaxWidth().height(8.dp)
            .graphicsLayer {
                scaleX = reveal
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .clip(RoundedCornerShape(4.dp)),
    ) {
        if (closedWeight > 0f) {
            Box(Modifier.weight(closedWeight).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        }
        if (restWeight > 0f) {
            Box(
                Modifier
                    .weight(restWeight)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        }
    }
}
