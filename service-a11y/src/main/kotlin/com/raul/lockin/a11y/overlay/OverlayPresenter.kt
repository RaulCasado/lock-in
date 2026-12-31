package com.raul.lockin.a11y.overlay

import android.content.Context
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Instant
import java.time.LocalTime

/** What the single reusable overlay is currently rendering. */
enum class OverlayKind {
    PAUSE,
    SESSION_PICKER,
    WAKE_QUESTION,
}

data class OverlayRequest(
    val packageName: String,
    val appLabel: String,
    val surface: SurfaceType?,
    val message: String,
    val durationSec: Int,
    val allowContinue: Boolean,
    /** Strict mode: the continue action only works after a long press. */
    val holdToContinue: Boolean = false,
    val reason: PauseReason,
    val kind: OverlayKind = OverlayKind.PAUSE,
    val initialMinutes: Int = 1,
    val maxMinutes: Int = 10,
    val reopenAt: LocalTime? = null,
    val modePhase: ModePhase? = null,
    val modeUntil: Instant? = null,
    val modeUntilLocal: LocalTime? = null,
)

internal fun PauseReason?.isBlock(): Boolean = this == PauseReason.BUDGET || this == PauseReason.SCROLL || this == PauseReason.MODE

interface OverlayPresenter {
    val isShowing: Boolean

    fun attach(context: Context)

    fun show(request: OverlayRequest, onAction: (PauseAction, Int) -> Unit)

    fun hide()

    fun detach()
}
