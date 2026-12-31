package com.raul.lockin.a11y.overlay

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.window.SplashScreen
import com.raul.lockin.a11y.screen.PauseActivity
import com.raul.lockin.core.model.pause.PauseAction
import dagger.hilt.android.qualifiers.ApplicationContext
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the pause screen renders. [token] changes only when a new presentation starts. */
data class PauseScreenModel(
    val token: Long,
    val request: OverlayRequest,
    /** elapsedRealtime at start: the countdown survives activity recreation. */
    val startedAtMs: Long,
)

/** Own activity so the blocked app stops and Back belongs to the pause; overlay fallback if launch fails. */
@Singleton
class ActivityPausePresenter @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val fallback: OverlayController,
) : OverlayPresenter {

    private val handler = Handler(Looper.getMainLooper())
    private val _screen = MutableStateFlow<PauseScreenModel?>(null)
    val screen: StateFlow<PauseScreenModel?> = _screen.asStateFlow()

    private var serviceContext: Context? = null
    private var onAction: ((PauseAction, Int) -> Unit)? = null
    private var activity: WeakReference<Activity>? = null
    private var activityVisible = false
    private var launchPending = false
    private var usingFallback = false
    private var activityBlockedUntil = 0L
    private var nextToken = 1L
    private var consumedToken = 0L
    private var lastLaunchAt = 0L
    private val watchdog = Runnable { onLaunchTimeout() }
    private val finishCovered = Runnable { finishActivity() }

    @Volatile
    private var showingSnapshot = false

    // Orders show/hide calls as issued, whatever thread they arrive on.
    private val calls = AtomicLong()

    @Volatile
    private var lastShowCall = 0L

    override val isShowing: Boolean
        get() = showingSnapshot

    override fun attach(context: Context) {
        serviceContext = context
        fallback.attach(context)
    }

    override fun show(request: OverlayRequest, onAction: (PauseAction, Int) -> Unit) {
        // isShowing is true as soon as show() returns, even off the main thread.
        showingSnapshot = true
        lastShowCall = calls.incrementAndGet()
        handler.runOnMain { showOnMain(request, onAction) }
    }

    override fun hide() {
        // A worker-posted hide can arrive after a newer show; ignore hides older than the latest show.
        val call = calls.incrementAndGet()
        handler.runOnMain { if (call > lastShowCall) hideOnMain() }
    }

    override fun detach() {
        handler.runOnMain {
            hideOnMain()
            fallback.detach()
            serviceContext = null
        }
    }

    /** Returns false for a stale launch so the activity can finish at once. */
    internal fun onActivityCreated(created: Activity): Boolean {
        if (_screen.value == null || usingFallback) return false
        activity?.get()?.takeIf { it !== created && !it.isFinishing }?.finish()
        activity = WeakReference(created)
        return true
    }

    internal fun onActivityStarted(started: Activity) {
        if (activity?.get() !== started) return
        activityVisible = true
        launchPending = false
        handler.removeCallbacks(watchdog)
        refreshSnapshot()
    }

    internal fun onActivityStopped(stopped: Activity) {
        if (activity?.get() !== stopped) return
        activityVisible = false
        refreshSnapshot()
    }

    internal fun onActivityDestroyed(destroyed: Activity) {
        if (activity?.get() !== destroyed) return
        activity = null
        activityVisible = false
        if (_screen.value != null && !usingFallback) {
            // Destroyed without hide(): report not showing so the next foreground event presents it again.
            Log.w(TAG, "pause activity destroyed while a pause was active")
        }
        refreshSnapshot()
    }

    /** One action per presentation: double taps and late clicks are dropped. */
    internal fun dispatch(token: Long, action: PauseAction, value: Int) {
        val model = _screen.value ?: return
        if (model.token != token || consumedToken == token) return
        consumedToken = token
        val duration = if (action == PauseAction.SESSION_STARTED) {
            value
        } else {
            ((SystemClock.elapsedRealtime() - model.startedAtMs) / MILLIS_PER_SECOND).toInt()
        }
        onAction?.invoke(action, duration)
    }

    private fun showOnMain(request: OverlayRequest, onAction: (PauseAction, Int) -> Unit) {
        this.onAction = onAction
        // Hide then show swaps a step in place: keep the same screen with no finish, relaunch or flash.
        handler.removeCallbacks(finishCovered)
        if (request.kind == OverlayKind.WAKE_QUESTION) {
            _screen.value = PauseScreenModel(nextToken++, request, SystemClock.elapsedRealtime())
            usingFallback = true
            fallback.show(request, ::onFallbackAction)
            refreshSnapshot()
            return
        }
        val previous = _screen.value
        val sameStep = previous != null &&
            previous.request.packageName == request.packageName &&
            previous.request.kind == request.kind &&
            (previous.request.reason == request.reason || request.kind != OverlayKind.PAUSE) &&
            consumedToken != previous.token
        val model = if (sameStep) {
            previous!!.copy(request = request)
        } else {
            PauseScreenModel(nextToken++, request, SystemClock.elapsedRealtime())
        }
        _screen.value = model
        if (usingFallback) {
            fallback.show(request, ::onFallbackAction)
            refreshSnapshot()
            return
        }
        val current = activity?.get()
        if (current != null && !current.isFinishing && activityVisible) {
            refreshSnapshot()
            return
        }
        launch()
    }

    private fun launch() {
        val now = SystemClock.elapsedRealtime()
        if (now < activityBlockedUntil) {
            startFallback("activity blocked recently")
            return
        }
        if (launchPending && now - lastLaunchAt < LAUNCH_TIMEOUT_MS) {
            refreshSnapshot()
            return
        }
        val context = serviceContext ?: appContext
        val intent = Intent(context, PauseActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_ANIMATION or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION,
        )
        val options = ActivityOptions.makeCustomAnimation(context, 0, 0).apply {
            splashScreenStyle = SplashScreen.SPLASH_SCREEN_STYLE_SOLID_COLOR
        }
        try {
            context.startActivity(intent, options.toBundle())
        } catch (error: ActivityNotFoundException) {
            startFallback("activity not found: ${error.message}")
            return
        } catch (error: SecurityException) {
            startFallback("activity start refused: ${error.message}")
            return
        }
        launchPending = true
        lastLaunchAt = now
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, LAUNCH_TIMEOUT_MS)
        refreshSnapshot()
    }

    private fun onLaunchTimeout() {
        if (!launchPending || _screen.value == null) return
        launchPending = false
        activityBlockedUntil = SystemClock.elapsedRealtime() + BLOCKED_RETRY_MS
        startFallback("activity did not start in ${LAUNCH_TIMEOUT_MS}ms")
    }

    private fun startFallback(why: String) {
        Log.w(TAG, "using overlay fallback: $why")
        val model = _screen.value ?: return
        usingFallback = true
        launchPending = false
        fallback.show(model.request, ::onFallbackAction)
        refreshSnapshot()
    }

    private fun onFallbackAction(action: PauseAction, value: Int) {
        // OverlayController already hid its window; keep the fallback mode for the next step.
        onAction?.invoke(action, value)
    }

    private fun hideOnMain() {
        handler.removeCallbacks(watchdog)
        _screen.value = null
        onAction = null
        launchPending = false
        if (usingFallback) {
            fallback.hide()
            usingFallback = false
        }
        handler.removeCallbacks(finishCovered)
        if (activity?.get() != null) handler.postDelayed(finishCovered, HIDE_GRACE_MS)
        refreshSnapshot()
    }

    private fun finishActivity() {
        if (_screen.value != null) return
        activity?.get()?.let { current ->
            if (!current.isFinishing) {
                current.finish()
                current.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
            }
        }
    }

    private fun refreshSnapshot() {
        showingSnapshot = when {
            _screen.value == null -> false
            usingFallback -> fallback.isShowing || consumedToken == _screen.value?.token
            else -> activityVisible || launchPending
        }
    }

    private companion object {
        const val TAG = "LockInPause"
        const val LAUNCH_TIMEOUT_MS = 1_500L

        /** How long a hidden pause screen waits for a follow-up show before finishing. */
        const val HIDE_GRACE_MS = 120L
        const val BLOCKED_RETRY_MS = 10 * 60_000L
        const val MILLIS_PER_SECOND = 1_000L
    }
}
