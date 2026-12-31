package com.raul.lockin.a11y.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.raul.lockin.a11y.R
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.core.designsystem.components.LockInPrimaryButton
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import kotlinx.coroutines.launch

private const val HOLD_TO_OPEN_MS = 1_600
private const val CONTINUE_FADE_MS = 500
private const val HOLD_RELEASE_MS = 220

@Composable
internal fun PauseActions(
    request: OverlayRequest,
    elapsed: State<Long>,
    reduceMotion: Boolean,
    pickedMinutes: () -> Int,
    onAction: (PauseAction, Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (request.kind) {
            OverlayKind.PAUSE -> {
                LockInPrimaryButton(
                    text = stringResource(R.string.pause_close),
                    onClick = { onAction(PauseAction.EXITED, 0) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (request.allowContinue) {
                    ContinueSlot(request, elapsed, reduceMotion, onAction)
                }
            }

            OverlayKind.WAKE_QUESTION -> {
                LockInPrimaryButton(stringResource(R.string.mode_wake_yes), { onAction(PauseAction.EXITED, 0) }, Modifier.fillMaxWidth())
                LockInTextButton(stringResource(R.string.mode_wake_no), { onAction(PauseAction.CONTINUED, 0) }, Modifier.fillMaxWidth())
            }

            OverlayKind.SESSION_PICKER -> {
                LockInPrimaryButton(
                    text = stringResource(R.string.pause_enter_minutes, pickedMinutes()),
                    onClick = { onAction(PauseAction.SESSION_STARTED, pickedMinutes()) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LockInTextButton(
                    text = stringResource(R.string.pause_close),
                    onClick = { onAction(PauseAction.EXITED, 0) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ContinueSlot(
    request: OverlayRequest,
    elapsed: State<Long>,
    reduceMotion: Boolean,
    onAction: (PauseAction, Int) -> Unit,
) {
    val waitMs = request.durationSec * 1_000L
    val ready by remember(waitMs) { derivedStateOf { elapsed.value >= waitMs } }
    val alpha by animateFloatAsState(
        targetValue = if (ready) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else CONTINUE_FADE_MS),
        label = "continue-alpha",
    )
    Box(if (ready) Modifier.graphicsLayer { this.alpha = alpha } else Modifier.reserveSpace()) {
        if (request.holdToContinue) {
            HoldButton(
                text = stringResource(R.string.pause_hold),
                onComplete = { onAction(PauseAction.CONTINUED, 0) },
            )
        } else {
            val label = if (request.reason == PauseReason.SESSION_EXPIRED) {
                R.string.pause_confirm_more
            } else {
                R.string.pause_enter
            }
            LockInTextButton(
                text = stringResource(label),
                onClick = { onAction(PauseAction.CONTINUED, 0) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun Modifier.reserveSpace(): Modifier = clearAndSetSemantics { }.layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout(content.width, content.height) { }
}

@Composable
private fun HoldButton(text: String, onComplete: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val fill = MaterialTheme.colorScheme.primaryContainer
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .drawBehind { drawRect(fill, size = Size(size.width * progress.value, size.height)) }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        val fillJob = scope.launch {
                            progress.animateTo(1f, tween(HOLD_TO_OPEN_MS, easing = LinearEasing))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onComplete()
                        }
                        tryAwaitRelease()
                        if (progress.value < 1f) {
                            fillJob.cancel()
                            scope.launch { progress.animateTo(0f, tween(HOLD_RELEASE_MS, easing = FastOutSlowInEasing)) }
                        }
                    },
                )
            }
            .semantics {
                role = Role.Button
                onClick(label = text) { false }
                onLongClick(label = text) {
                    onComplete()
                    true
                }
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
