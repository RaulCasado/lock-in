package com.raul.lockin.a11y.screen

import android.content.res.Resources
import com.raul.lockin.a11y.R
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.format.DateTimeFormatter

internal fun pauseHeadline(resources: Resources, request: OverlayRequest): String = when (request.kind) {
    OverlayKind.SESSION_PICKER -> resources.getString(R.string.pause_title_picker)

    OverlayKind.WAKE_QUESTION -> resources.getString(R.string.mode_wake_title)

    OverlayKind.PAUSE -> when (request.reason) {
        PauseReason.SCROLL -> resources.getString(R.string.scroll_closed_title)
        PauseReason.MODE -> resources.getString(R.string.mode_closed_title)
        else -> DefaultMessages.shown(request.message, resources.configuration.locales[0].language)
    }
}

internal fun pauseDetail(resources: Resources, request: OverlayRequest): String? = when (request.kind) {
    OverlayKind.WAKE_QUESTION -> resources.getString(R.string.mode_wake_detail)

    OverlayKind.PAUSE -> when (request.reason) {
        PauseReason.BUDGET -> resources.getString(R.string.pause_title_budget)

        PauseReason.SESSION_EXPIRED -> resources.getString(R.string.pause_title_expired)

        PauseReason.SURFACE -> request.surface?.let { surface ->
            resources.getString(R.string.pause_title_surface, resources.getString(surface.labelRes()))
        }

        PauseReason.SCROLL -> request.reopenAt?.let {
            resources.getString(R.string.scroll_closed_detail, it.format(DateTimeFormatter.ofPattern("HH:mm")))
        } ?: resources.getString(R.string.scroll_closed_auto_time)

        PauseReason.MODE -> modeDetail(resources, request)

        else -> null
    }

    else -> null
}

private fun modeDetail(resources: Resources, request: OverlayRequest): String? {
    val label = request.modePhase?.let {
        resources.getString(
            when (it) {
                ModePhase.BEFORE_SLEEP -> R.string.mode_phase_before
                ModePhase.SLEEPING -> R.string.mode_phase_sleeping
                ModePhase.FIRST_HOUR -> R.string.mode_phase_first_hour
                ModePhase.FOCUS -> R.string.mode_phase_focus
            },
        )
    } ?: return null
    val until = request.modeUntilLocal?.format(DateTimeFormatter.ofPattern("HH:mm"))
    return if (until == null) label else label + "\n" + resources.getString(R.string.mode_closed_until, until)
}

private fun SurfaceType.labelRes(): Int = when (this) {
    SurfaceType.REELS -> R.string.surface_reels
    SurfaceType.STORIES -> R.string.surface_stories
    SurfaceType.SHORTS -> R.string.surface_shorts
}
