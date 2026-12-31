package com.raul.lockin.a11y.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.a11y.overlay.PauseScreenModel
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason

@Composable
internal fun PauseScreen(model: PauseScreenModel, reduceMotion: Boolean, onAction: (PauseAction, Int) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AnimatedContent(
            targetState = model,
            contentKey = { it.token },
            transitionSpec = {
                val inMs = if (reduceMotion) 0 else 240
                val outMs = if (reduceMotion) 0 else 120
                fadeIn(tween(inMs, delayMillis = outMs)) togetherWith fadeOut(tween(outMs))
            },
            label = "pause-step",
        ) { step ->
            PauseStep(step, reduceMotion, onAction)
        }
    }
}

@Composable
private fun PauseStep(model: PauseScreenModel, reduceMotion: Boolean, onAction: (PauseAction, Int) -> Unit) {
    val request = model.request
    val elapsed = rememberElapsed(model.startedAtMs)
    var pickedMinutes by remember(model.token) { mutableIntStateOf(request.initialMinutes) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp, bottom = 16.dp),
    ) {
        Text(
            text = request.appLabel,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            when (request.kind) {
                OverlayKind.PAUSE, OverlayKind.WAKE_QUESTION -> PauseCentre(request, elapsed)
                OverlayKind.SESSION_PICKER -> PickerCentre(request) { pickedMinutes = it }
            }
        }
        PauseActions(
            request = request,
            elapsed = elapsed,
            reduceMotion = reduceMotion,
            pickedMinutes = { pickedMinutes },
            onAction = onAction,
        )
    }
}

@Composable
private fun PauseCentre(request: OverlayRequest, elapsed: State<Long>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        PauseHeadline(request)
        Spacer(Modifier.height(40.dp))
        if (request.reason != PauseReason.SCROLL && request.reason != PauseReason.MODE) PauseCountdown(elapsed, request.durationSec)
        pauseDetail(LocalResources.current, request)?.let { detail ->
            Spacer(Modifier.height(16.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PickerCentre(request: OverlayRequest, onSelected: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        PauseHeadline(request)
        Spacer(Modifier.height(24.dp))
        MinuteWheel(
            initial = request.initialMinutes,
            max = request.maxMinutes,
            onSelected = onSelected,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun PauseHeadline(request: OverlayRequest) {
    Text(
        text = pauseHeadline(LocalResources.current, request),
        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Light),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Start,
        modifier = Modifier.fillMaxWidth(),
    )
}
