package com.raul.lockin.a11y.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.NumberPicker
import android.widget.TextView
import android.widget.Toast
import com.raul.lockin.a11y.R
import com.raul.lockin.a11y.screen.pauseDetail
import com.raul.lockin.a11y.screen.pauseHeadline
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.protection.ProtectionStateStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OverlayController @Inject constructor(
    private val windowFactory: OverlayWindowFactory,
    private val protectionStateStore: ProtectionStateStore,
    private val audio: OverlayAudio,
) : OverlayPresenter {

    private var context: Context? = null
    private var window: OverlayWindow? = null
    private var root: View? = null
    private var title: TextView? = null
    private var message: TextView? = null
    private var countdown: TextView? = null
    private var surface: TextView? = null
    private var continueButton: Button? = null
    private var closeButton: Button? = null
    private var pickerContainer: View? = null
    private var minutePicker: NumberPicker? = null
    private var actionHandler: ((PauseAction, Int) -> Unit)? = null

    @Volatile
    private var showing = false
    private var shownAtMillis: Long = 0L
    private var countdownValue: Int = 0
    private var countdownTotal: Int = 0
    private var currentKind: OverlayKind = OverlayKind.PAUSE
    private var currentPackage: String? = null
    private var currentReason: PauseReason? = null
    private var currentAllowContinue = false
    private var currentHoldToContinue = false
    private val handler = Handler(Looper.getMainLooper())
    private var tick: Runnable? = null

    override val isShowing: Boolean get() = showing

    override fun attach(context: Context) {
        this.context = context
        if (window == null) window = windowFactory.create(context)
        if (root == null) inflate(context)
    }

    override fun show(request: OverlayRequest, onAction: (PauseAction, Int) -> Unit) {
        handler.runOnMain { showOnMain(request, onAction) }
    }

    private fun showOnMain(request: OverlayRequest, onAction: (PauseAction, Int) -> Unit) {
        val context = context ?: return
        if (window == null) window = windowFactory.create(context)
        val view = root ?: inflate(context)
        if (refreshInPlace(context, view, request, onAction)) return
        present(context, view, request, onAction)
    }

    private fun refreshInPlace(
        context: Context,
        view: View,
        request: OverlayRequest,
        onAction: (PauseAction, Int) -> Unit,
    ): Boolean {
        val hardBlock = currentReason.isBlock() || request.reason.isBlock() || currentPackage != request.packageName
        if (!showing || !view.isAttachedToWindow) return false
        if (hardBlock) return false
        if (currentKind != request.kind || request.kind != OverlayKind.PAUSE) return false
        // Update in place: removing and re-adding the window blinked and restarted the countdown.
        actionHandler = onAction
        applyTexts(context, request)
        applyPicker(context, request)
        applyControls(context, request)
        val resetCountdown = request.durationSec != countdownTotal ||
            request.allowContinue != currentAllowContinue ||
            request.holdToContinue != currentHoldToContinue
        updateCurrent(request)
        if (resetCountdown) {
            countdownTotal = request.durationSec
            countdownValue = request.durationSec
            restartCountdown(request)
            applyControls(context, request)
        } else {
            applyCountdown()
        }
        return true
    }

    private fun updateCurrent(request: OverlayRequest) {
        currentKind = request.kind
        currentPackage = request.packageName
        currentReason = request.reason
        currentAllowContinue = request.allowContinue
        currentHoldToContinue = request.holdToContinue
    }

    private fun present(
        context: Context,
        view: View,
        request: OverlayRequest,
        onAction: (PauseAction, Int) -> Unit,
    ) {
        if (showing) stopShowing()
        actionHandler = onAction
        updateCurrent(request)
        shownAtMillis = SystemClock.elapsedRealtime()
        countdownTotal = request.durationSec
        countdownValue = request.durationSec
        applyTexts(context, request)
        applyPicker(context, request)
        applyControls(context, request)
        applyCountdown()
        try {
            window?.addView(view, layoutParams())
            showing = true
            protectionStateStore.reportOverlayError(null)
        } catch (expected: WindowManager.BadTokenException) {
            failedShow("bad_token", expected)
            return
        } catch (expected: IllegalStateException) {
            failedShow("illegal_state", expected)
            return
        } catch (expected: SecurityException) {
            failedShow("security", expected)
            return
        } catch (expected: IllegalArgumentException) {
            failedShow("already_attached", expected)
            return
        }
        audio.hold()
        if (request.kind == OverlayKind.PAUSE && request.reason != PauseReason.SCROLL && request.reason != PauseReason.MODE) {
            restartCountdown(request)
        }
    }

    private fun applyTexts(context: Context, request: OverlayRequest) {
        title?.text = pauseHeadline(context.resources, request)
        val detail = pauseDetail(context.resources, request)
        message?.text = detail.orEmpty()
        message?.visibility = if (detail == null) View.GONE else View.VISIBLE
        surface?.text = request.appLabel
        countdown?.visibility = if (request.kind == OverlayKind.PAUSE && request.reason != PauseReason.SCROLL &&
            request.reason != PauseReason.MODE
        ) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun applyCountdown() {
        val context = context ?: return
        if (currentKind != OverlayKind.PAUSE) {
            countdown?.text = ""
            return
        }
        countdown?.text = context.getString(R.string.pause_remaining, countdownValue)
        countdown?.contentDescription = if (countdownValue > 0) {
            context.resources.getQuantityString(
                R.plurals.pause_remaining_description,
                countdownValue,
                countdownValue,
            )
        } else {
            context.getString(R.string.pause_ready)
        }
    }

    private fun applyControls(context: Context, request: OverlayRequest) {
        closeButton?.text = when (request.kind) {
            OverlayKind.SESSION_PICKER -> context.getString(R.string.pause_enter_minutes, minutePicker?.value ?: request.initialMinutes)
            OverlayKind.WAKE_QUESTION -> context.getString(R.string.mode_wake_yes)
            OverlayKind.PAUSE -> context.getString(R.string.pause_close)
        }
        continueButton?.let { button ->
            val label = when (request.kind) {
                OverlayKind.PAUSE -> when {
                    request.holdToContinue -> R.string.pause_hold
                    request.reason == PauseReason.SESSION_EXPIRED -> R.string.pause_confirm_more
                    else -> R.string.pause_enter
                }

                OverlayKind.SESSION_PICKER -> R.string.pause_close

                OverlayKind.WAKE_QUESTION -> R.string.mode_wake_no
            }
            button.text = context.getString(label)
            if (request.kind == OverlayKind.PAUSE && request.holdToContinue) {
                button.setOnClickListener {
                    Toast.makeText(context, R.string.pause_hold, Toast.LENGTH_SHORT).show()
                }
                button.setOnLongClickListener {
                    secondaryAction()
                    true
                }
            } else {
                button.setOnLongClickListener(null)
                button.setOnClickListener { secondaryAction() }
            }
            button.visibility = when {
                request.kind == OverlayKind.WAKE_QUESTION || request.kind == OverlayKind.SESSION_PICKER -> View.VISIBLE
                !request.allowContinue -> View.GONE
                shouldShowContinue(request) -> View.VISIBLE
                else -> View.INVISIBLE
            }
        }
    }

    private fun shouldShowContinue(request: OverlayRequest): Boolean {
        if (request.kind != OverlayKind.PAUSE || !request.allowContinue) return false
        // No early tap or long press: the whole countdown has to run out.
        return countdownValue <= 0
    }

    private fun applyPicker(context: Context, request: OverlayRequest) {
        val isPicker = request.kind == OverlayKind.SESSION_PICKER
        pickerContainer?.visibility = if (isPicker) View.VISIBLE else View.GONE
        val picker = minutePicker ?: return
        if (!isPicker) return
        val maxMinutes = request.maxMinutes.coerceAtLeast(1)
        picker.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        picker.minValue = 1
        picker.maxValue = maxMinutes
        val unit = context.getString(R.string.pause_minutes_unit)
        picker.displayedValues = (1..maxMinutes).map { minutes -> "$minutes $unit" }.toTypedArray()
        picker.value = request.initialMinutes.coerceIn(1, maxMinutes)
        picker.wrapSelectorWheel = false
        picker.setTextColor(context.getColor(R.color.overlay_text_primary))
        picker.setTextSize(context.resources.getDimension(R.dimen.overlay_picker_text_size))
        picker.setSelectionDividerHeight(0)
        picker.contentDescription = context.getString(R.string.pause_wheel_description)
        picker.setOnValueChangedListener { _, _, minutes ->
            if (currentKind == OverlayKind.SESSION_PICKER) {
                closeButton?.text = context.getString(R.string.pause_enter_minutes, minutes)
            }
        }
    }

    private fun restartCountdown(request: OverlayRequest) {
        tick?.let(handler::removeCallbacks)
        val runnable = object : Runnable {
            override fun run() {
                countdownValue = (countdownValue - 1).coerceAtLeast(0)
                applyCountdown()
                if (shouldShowContinue(request)) {
                    continueButton?.visibility = View.VISIBLE
                }
                if (countdownValue > 0) {
                    handler.postDelayed(this, TICK_MS)
                }
            }
        }
        tick = runnable
        handler.postDelayed(runnable, TICK_MS)
    }

    override fun hide() {
        handler.runOnMain { stopShowing() }
    }

    private fun stopShowing() {
        showing = false
        tick?.let(handler::removeCallbacks)
        tick = null
        audio.release()
        actionHandler = null
        val view = root ?: return
        if (!view.isAttachedToWindow) return
        try {
            window?.removeViewImmediate(view)
        } catch (expected: IllegalArgumentException) {
            reportFailure("OverlayController", expected)
        } catch (expected: SecurityException) {
            reportFailure("OverlayController", expected)
        }
    }

    override fun detach() {
        handler.runOnMain {
            stopShowing()
            root = null
            context = null
            window = null
        }
    }

    private fun inflate(context: Context): View {
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_pause, FrameLayout(context), false)
        root = view
        title = view.findViewById(R.id.overlay_title)
        message = view.findViewById(R.id.overlay_message)
        countdown = view.findViewById(R.id.overlay_countdown)
        surface = view.findViewById(R.id.overlay_surface)
        continueButton = view.findViewById(R.id.overlay_continue)
        closeButton = view.findViewById(R.id.overlay_close)
        pickerContainer = view.findViewById(R.id.overlay_picker)
        minutePicker = view.findViewById(R.id.overlay_minutes)
        closeButton?.setOnClickListener { primaryAction() }
        return view
    }

    private fun primaryAction() {
        when (currentKind) {
            OverlayKind.PAUSE, OverlayKind.WAKE_QUESTION -> finish(PauseAction.EXITED)
            OverlayKind.SESSION_PICKER -> finish(PauseAction.SESSION_STARTED, minutePicker?.value ?: 1)
        }
    }

    private fun secondaryAction() {
        when (currentKind) {
            OverlayKind.PAUSE, OverlayKind.WAKE_QUESTION -> finish(PauseAction.CONTINUED)
            OverlayKind.SESSION_PICKER -> finish(PauseAction.EXITED)
        }
    }

    private fun finish(action: PauseAction, value: Int? = null) {
        val duration = value ?: ((SystemClock.elapsedRealtime() - shownAtMillis) / MILLIS_PER_SECOND).toInt()
        val callback = actionHandler
        hide()
        callback?.invoke(action, duration)
    }

    private fun failedShow(error: String, failure: Throwable) {
        reportFailure("OverlayController", failure)
        stopShowing()
        protectionStateStore.reportOverlayError(error)
    }

    private fun layoutParams(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        setFitInsetsTypes(0)
    }

    internal fun <T : View> findViewByIdForTesting(id: Int): T? = root?.findViewById(id)

    private companion object {
        const val TICK_MS = 1_000L
        const val MILLIS_PER_SECOND = 1_000L
    }
}

internal fun Handler.runOnMain(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
        block()
    } else {
        post(block)
    }
}
