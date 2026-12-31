package com.raul.lockin.a11y.screen

import android.os.SystemClock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.raul.lockin.a11y.R
import kotlinx.coroutines.delay

private const val TICK_MS = 100L
private const val MILLIS_PER_SECOND = 1_000L

@Composable
internal fun rememberElapsed(startedAtMs: Long): State<Long> = produceState(
    initialValue = elapsedSince(startedAtMs),
    key1 = startedAtMs,
) {
    while (true) {
        delay(TICK_MS)
        value = elapsedSince(startedAtMs)
    }
}

@Composable
internal fun PauseCountdown(elapsed: State<Long>, durationSec: Int) {
    val remaining by remember(durationSec) {
        derivedStateOf { remainingSeconds(elapsed.value, durationSec) }
    }
    val description = if (remaining > 0) {
        pluralStringResource(R.plurals.pause_remaining_description, remaining, remaining)
    } else {
        stringResource(R.string.pause_ready)
    }
    Text(
        text = stringResource(R.string.pause_remaining, remaining),
        style = MaterialTheme.typography.displayLarge.copy(
            fontWeight = FontWeight.Light,
            fontFeatureSettings = "tnum",
        ),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { contentDescription = description },
    )
}

internal fun remainingSeconds(elapsedMs: Long, durationSec: Int): Int {
    val left = durationSec * MILLIS_PER_SECOND - elapsedMs
    return if (left <= 0) 0 else ((left + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
}

private fun elapsedSince(startedAtMs: Long): Long = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
