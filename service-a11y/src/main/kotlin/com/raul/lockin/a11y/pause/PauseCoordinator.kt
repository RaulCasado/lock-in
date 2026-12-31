package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.raul.lockin.a11y.R
import com.raul.lockin.a11y.detection.SurfaceDetectionSource
import com.raul.lockin.a11y.detection.isInPictureInPicture
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayPresenter
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.a11y.overlay.isBlock
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.model.appConfigFor
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.data.repository.PauseEventRepository
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.domain.mode.active
import com.raul.lockin.core.domain.mode.closedByMode
import com.raul.lockin.core.domain.mode.dismissQuestion
import com.raul.lockin.core.domain.mode.questionDue
import com.raul.lockin.core.domain.mode.wake
import com.raul.lockin.core.domain.pause.BudgetState
import com.raul.lockin.core.domain.pause.PauseDecision
import com.raul.lockin.core.domain.pause.PausePolicy
import com.raul.lockin.core.domain.pause.PauseRequest
import com.raul.lockin.core.domain.scroll.ScrollApps
import com.raul.lockin.core.domain.scroll.ScrollStatus
import com.raul.lockin.core.domain.scroll.isScrollSurface
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.config.isPauseActive
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.FallbackMode
import com.raul.lockin.core.model.rules.SurfaceDetection
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface HomeNavigator {
    fun goHome(service: AccessibilityService)

    /** Leaves the current screen (Reels, Shorts...) but stays inside the app. */
    fun back(service: AccessibilityService)

    fun dismissPictureInPicture(service: AccessibilityService, packageName: String): Boolean
}

@Singleton
class AndroidHomeNavigator @Inject constructor() : HomeNavigator {
    override fun goHome(service: AccessibilityService) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    }

    override fun back(service: AccessibilityService) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    }

    override fun dismissPictureInPicture(service: AccessibilityService, packageName: String): Boolean {
        val root = try {
            service.windows.firstNotNullOfOrNull { window ->
                window.root?.takeIf { window.isInPictureInPicture() && it.packageName?.toString() == packageName }
            }
        } catch (expected: SecurityException) {
            reportFailure("AndroidHomeNavigator", expected)
            null
        } catch (expected: IllegalStateException) {
            reportFailure("AndroidHomeNavigator", expected)
            null
        } ?: return false
        return root.performAction(AccessibilityNodeInfo.ACTION_DISMISS)
    }
}

interface ScrollNotice {
    fun show(service: AccessibilityService)
}

@Singleton
class AndroidScrollNotice @Inject constructor() : ScrollNotice {
    override fun show(service: AccessibilityService) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(service, R.string.scroll_one_minute_left, Toast.LENGTH_SHORT).show()
        }
    }
}

private data class PauseContext(
    val service: AccessibilityService,
    val app: ForegroundApp,
    val appConfig: AppConfig,
    val lockInConfig: LockInConfig,
)

private data class PauseStep(
    val surface: SurfaceType?,
    val reason: PauseReason,
    val kind: OverlayKind = OverlayKind.PAUSE,
    val durationSec: Int = 0,
    val allowContinue: Boolean = false,
    val holdToContinue: Boolean = false,
    val reopenAt: LocalTime? = null,
    val modePhase: ModePhase? = null,
    val modeUntil: Instant? = null,
)

private data class PendingBack(val packageName: String, val until: Instant)

private data class ExitMark(
    val packageName: String,
    val at: Instant,
    val fromBack: Boolean = false,
)

private val EXIT_GRACE: Duration = Duration.ofSeconds(2)

@Singleton
class PauseCoordinator @Inject constructor(
    private val overlay: OverlayPresenter,
    private val configRepository: ConfigRepository,
    private val pauseEventRepository: PauseEventRepository,
    private val surfaceDetector: SurfaceDetectionSource,
    private val rulesSource: SurfaceRulesSource,
    private val usageEventReader: UsageEventReader,
    private val budgetGate: BudgetGate,
    private val policy: PausePolicy,
    private val homeNavigator: HomeNavigator,
    private val clock: Clock,
    private val scrollGate: ScrollGate,
    private val scrollNotice: ScrollNotice,
    private val modeStore: ModeStateStore,
) : PauseSink {
    private val mutex = Mutex()
    internal val sessions = ChosenSessions()
    private var scope: CoroutineScope? = null
    private var service: AccessibilityService? = null
    private var latestConfig: LockInConfig? = null
    internal var currentPackage: String? = null
        private set
    private var currentRequest: OverlayRequest? = null
    private var lastClosedAt: Instant? = null
    private var foregroundStartedAt: Instant? = null
    private var watched: ForegroundApp? = null

    // The pause the user just left with "Salir", while the home transition is still running.
    private var lastExit: ExitMark? = null
    private val pendingBack = PendingBackAction()
    private val surfaceHide = SurfaceHideTimer()
    private val scroll = ScrollWatch()
    private val modes = ModeWatch()
    private val sessionTurn = SessionTurn()
    private var pausesShown = 0

    override fun start(scope: CoroutineScope) {
        this.scope = scope
        scope.launch { configRepository.config.collect { latestConfig = it } }
        scope.launch { modeStore.mode.drop(1).collect { recheck() } }
    }

    override fun stop() {
        scope = null
        service = null
        surfaceHide.clear()
        scroll.cancel()
        sessions.clearAll()
        currentPackage = null
        watched = null
        modes.unlockPending = false
        currentRequest = null
        foregroundStartedAt = null
        pendingBack.clear()
        overlay.hide()
    }

    override suspend fun onForeground(service: AccessibilityService, app: ForegroundApp) {
        this.service = service
        mutex.withLock {
            if (pendingBack.consume(service, app.packageName)) return
            watched = app
            if (modes.keepsAsking()) return
            handleForeground(service, app)
        }
    }

    private suspend fun recheck() = mutex.withLock {
        val currentService = service ?: return
        val app = watched ?: return
        if (!modes.asking) handleForeground(currentService, app)
    }

    private suspend fun handleForeground(service: AccessibilityService, app: ForegroundApp) {
        if (modes.check(service, app)) return
        val context = contextFor(service, app)
        if (context == null) {
            clearLocked()
            return
        }
        val packageChanged = trackPackageChange(app.packageName)
        if (scroll.check(context)) return
        if (!isPauseActive(context.appConfig)) {
            cancelCurrentLocked()
            sessions.clear(app.packageName)
            return
        }
        if (restoreLostPause(service, app.packageName, packageChanged)) return
        if (replaceStrictPause(context)) return
        if (isInsideExitGrace(lastExit, app.packageName, clock)) return
        if (isCurrentBudgetBlock(currentRequest, app.packageName)) return
        if (showBudgetBlock(context, surface = null) { sessions.clear(app.packageName) }) return
        if (ownsOverlayUntilAnswered(currentRequest, app.packageName)) return
        if (sessionTurn.handleExpired(context)) return
        if (ownsAppOpenPause(currentRequest, app.packageName)) return
        if (context.appConfig.blockMode == BlockMode.WHOLE_APP) {
            show(context, PauseStep(surface = null, reason = PauseReason.APP_OPEN))
            return
        }
        detectSurface(context)
    }

    override suspend fun onForegroundLost() = mutex.withLock {
        watched = null
        if (!modes.asking) clearLocked()
    }

    override suspend fun onScreenOff() = mutex.withLock {
        watched = null
        modes.unlockPending = true
        clearLocked()
    }

    override suspend fun onUserPresent() {
        mutex.withLock { modes.askIfAwake() }
    }

    private suspend fun contextFor(service: AccessibilityService, app: ForegroundApp): PauseContext? {
        val config = latestConfig ?: configRepository.config.first()
        latestConfig = config
        val appConfig = appConfigFor(config, app.packageName) ?: return null
        return PauseContext(service, app, appConfig, config)
    }

    private fun trackPackageChange(packageName: String): Boolean {
        val changed = currentPackage != packageName
        if (changed) {
            // A different app ends the exit transition: coming back is a new entry.
            lastExit = lastExit?.takeIf { it.fromBack && it.packageName == packageName }
            lastClosedAt = null
            cancelCurrentLocked()
            surfaceHide.cancel()
            currentPackage = packageName
            foregroundStartedAt = clock.now()
        }
        return changed
    }

    private suspend fun restoreLostPause(service: AccessibilityService, packageName: String, packageChanged: Boolean): Boolean {
        val active = currentRequest ?: return false
        if (packageChanged || active.packageName != packageName || overlay.isShowing) return false
        // The pause lost its window; show the same step with its original countdown.
        withContext(Dispatchers.Main.immediate) {
            overlay.show(active) { action, value -> onOverlayAction(active, action, value, service) }
        }
        return true
    }

    private suspend fun replaceStrictPause(context: PauseContext): Boolean {
        if (sessionsAllowed(context.lockInConfig)) return false
        val active = currentRequest ?: return false
        if (!needsStrictReplacement(active, context.app.packageName)) return false
        // Strictness changed under a timed overlay: replace it now.
        cancelCurrentLocked()
        present(context, strictPause(context, active.surface, active.reason))
        return true
    }

    private suspend fun detectSurface(context: PauseContext) {
        val packageName = context.app.packageName
        val rules = rulesSource.rulesFor(packageName)
        val detection = if (ScrollApps.isPartial(packageName)) scroll.detected else surfaceDetector.detect(context.service, packageName)
        if (detection != null) {
            surfaceHide.cancel()
            if (detection.type in context.appConfig.disabledSurfaces) {
                surfaceHide.schedule(packageName)
                return
            }
            show(context, PauseStep(surface = detection.type, reason = PauseReason.SURFACE))
            return
        }
        if (context.appConfig.fallbackBlockWholeApp || rules?.fallback == FallbackMode.WHOLE_APP) {
            surfaceHide.cancel()
            show(context, PauseStep(surface = null, reason = PauseReason.APP_OPEN))
            return
        }
        surfaceHide.schedule(packageName)
    }

    private suspend fun showBudgetBlock(context: PauseContext, surface: SurfaceType?, beforeShow: () -> Unit = {}): Boolean {
        val budget = budgetState(context)
        if (budget != BudgetState.BLOCKED && budget != BudgetState.EXHAUSTED) return false
        beforeShow()
        show(context, PauseStep(surface = surface, reason = PauseReason.APP_OPEN))
        return true
    }

    private suspend fun budgetState(context: PauseContext): BudgetState {
        val settings = (latestConfig ?: configRepository.config.first()).settings
        val liveStart = foregroundStartedAt.takeIf { currentPackage == context.app.packageName }
        return budgetGate.state(context.appConfig, settings, liveStart)
    }

    private suspend fun show(context: PauseContext, step: PauseStep) {
        val packageName = context.app.packageName
        val sameRequest = currentRequest?.let {
            it.packageName == packageName && it.surface == step.surface && it.reason == step.reason
        } == true
        if (sameRequest && overlay.isShowing) return
        val budget = budgetState(context)
        val request = PauseRequest(
            packageName = packageName,
            surface = step.surface,
            reason = step.reason,
            now = clock.now(),
            screenInteractive = usageEventReader.isScreenInteractive(),
            budget = budget,
            strictness = context.lockInConfig.settings.strictness,
            config = context.appConfig,
        )
        when (val decision = policy.decide(request, lastClosedAt)) {
            is PauseDecision.Suppress -> cancelCurrentLocked()
            is PauseDecision.Show -> present(context, decision.pauseStep(step.surface))
        }
    }

    private suspend fun present(context: PauseContext, step: PauseStep): Boolean {
        scrollGate.check(false, context.lockInConfig.settings.scroll)
        val packageName = context.app.packageName
        val previous = currentRequest
        val refreshInPlace = previous != null &&
            previous.packageName == packageName &&
            previous.kind == step.kind &&
            !previous.reason.isBlock() &&
            !step.reason.isBlock()
        if (previous != null && !refreshInPlace) cancelCurrentLocked()
        val request = OverlayRequest(
            packageName = packageName,
            appLabel = context.appConfig.label,
            surface = step.surface,
            message = if (refreshInPlace) previous.message else messageFor(context.lockInConfig, pausesShown),
            durationSec = step.durationSec,
            allowContinue = step.allowContinue,
            holdToContinue = step.holdToContinue,
            reason = step.reason,
            kind = step.kind,
            reopenAt = step.reopenAt,
            modePhase = step.modePhase,
            modeUntil = step.modeUntil,
            modeUntilLocal = step.modeUntil?.atZone(clock.zoneId())?.toLocalTime(),
        )
        var presented = false
        withContext(Dispatchers.Main.immediate) {
            overlay.show(request) { action, value -> onOverlayAction(request, action, value, context.service) }
            presented = overlay.isShowing
        }
        if (!presented) return false
        currentRequest = request
        if (!refreshInPlace) {
            if (step.kind == OverlayKind.PAUSE) pausesShown++
            record(request, PauseAction.SHOWN, 0)
        }
        return true
    }

    private fun onOverlayAction(
        request: OverlayRequest,
        action: PauseAction,
        value: Int,
        service: AccessibilityService?,
    ) {
        val currentScope = scope ?: return
        currentScope.launch {
            mutex.withLock {
                if (request.kind == OverlayKind.WAKE_QUESTION) {
                    modes.answer(action)
                    return@launch
                }
                // Leaving the app clears the cooldown; Back from a surface stays in the app and keeps it.
                if (action == PauseAction.EXITED && !request.isSurfaceExit()) {
                    lastClosedAt = null
                } else {
                    lastClosedAt = clock.now()
                }
                currentRequest = null
                when (action) {
                    PauseAction.CONTINUED -> {
                        record(request, action, value)
                        showPicker(request, service)
                    }

                    PauseAction.SESSION_STARTED -> sessionTurn.startSelected(request, value, service)

                    PauseAction.EXITED -> exitApp(request, value, service)

                    else -> record(request, action, value)
                }
                if (currentRequest == null) {
                    // Steps update the same screen in place; hide only when nothing replaced the step.
                    withContext(Dispatchers.Main.immediate) { overlay.hide() }
                    if (action == PauseAction.SESSION_STARTED && currentPackage == request.packageName) {
                        val config = latestConfig ?: configRepository.config.first()
                        scrollGate.check(
                            ScrollApps.isWhole(request.packageName) || request.surface.isScrollSurface(),
                            config.settings.scroll,
                        )
                    }
                }
            }
        }
    }

    private suspend fun revalidate(packageName: String, service: AccessibilityService?, blockSurface: SurfaceType?): PauseContext? {
        val config = latestConfig ?: configRepository.config.first()
        latestConfig = config
        val appConfig = appConfigFor(config, packageName) ?: return null
        if (!isPauseActive(appConfig)) return null
        val currentService = service ?: return null
        val context = PauseContext(currentService, ForegroundApp(packageName, null), appConfig, config)
        if (showBudgetBlock(context, blockSurface)) return null
        return context
    }

    private suspend fun showPicker(request: OverlayRequest, service: AccessibilityService?) {
        val currentService = service ?: return
        if (currentPackage != request.packageName) return
        val context = revalidate(request.packageName, currentService, request.surface) ?: return
        present(context, PauseStep(request.surface, request.reason, OverlayKind.SESSION_PICKER, allowContinue = true))
    }

    private suspend fun exitApp(request: OverlayRequest, value: Int, service: AccessibilityService?) {
        sessions.clear(request.packageName)
        if (request.isSurfaceExit()) {
            // Closing the pause reveals the app; the next foreground sends Back once.
            pendingBack.arm(request.packageName, clock.now().plus(PENDING_BACK_WINDOW))
        } else {
            lastExit = ExitMark(request.packageName, clock.now())
            withContext(Dispatchers.Main.immediate) {
                service?.let(homeNavigator::goHome)
            }
        }
        record(
            request,
            if (request.reason.isBlock()) PauseAction.BLOCKED else PauseAction.EXITED,
            value,
        )
    }

    private fun cancelCurrentLocked() {
        val request = currentRequest ?: return
        overlay.hide()
        currentRequest = null
        record(request, PauseAction.CANCELLED, 0)
    }

    private suspend fun clearLocked() {
        surfaceHide.clear()
        scroll.stop((latestConfig ?: configRepository.config.first()).settings.scroll)
        cancelCurrentLocked()
        currentPackage = null
        foregroundStartedAt = null
        lastClosedAt = null
    }

    private inner class SessionTurn {
        suspend fun handleExpired(context: PauseContext): Boolean {
            val now = clock.now()
            val sessionEnd = sessions.endAt(context.app.packageName) ?: return false
            if (now.isBefore(sessionEnd)) return true
            sessions.clear(context.app.packageName)
            present(context, expiredPause(context))
            return true
        }

        suspend fun startSelected(request: OverlayRequest, value: Int, service: AccessibilityService?) {
            if (currentPackage != request.packageName) return
            val currentService = service ?: return
            revalidate(request.packageName, currentService, blockSurface = null) ?: return
            val minutes = value.coerceIn(MIN_SESSION_MINUTES, MAX_SESSION_MINUTES)
            if (currentPackage != request.packageName) return
            sessions.start(request.packageName, clock.now(), minutes)
            scheduleExpiry(request.packageName, minutes)
            record(request, PauseAction.SESSION_STARTED, minutes * SECONDS_PER_MINUTE)
        }

        private fun scheduleExpiry(packageName: String, minutes: Int) {
            val currentScope = scope ?: return
            sessions.scheduleExpiry(packageName, minutes, currentScope) {
                mutex.withLock {
                    if (!sessions.expire(packageName)) return@withLock
                    if (currentPackage != packageName) return@withLock
                    val context = revalidate(packageName, service, blockSurface = null) ?: return@withLock
                    if (currentRequest?.packageName == packageName) return@withLock
                    present(context, expiredPause(context))
                }
            }
        }
    }

    private inner class ScrollWatch {
        private var job: Job? = null
        private var warned = false
        var detected: SurfaceDetection? = null

        suspend fun check(context: PauseContext): Boolean {
            val pkg = context.app.packageName
            val closure = context.lockInConfig.settings.scroll
            if (!ScrollApps.isScroll(pkg)) return stop(closure).let { false }
            detected = if (ScrollApps.isPartial(pkg)) surfaceDetector.detect(context.service, pkg) else null
            val surface = detected?.type?.takeIf { it.isScrollSurface() }
            val scrolling = surface != null || ScrollApps.isWhole(pkg)
            val shown = currentRequest
            val status = scrollGate.check(counting = closure.enabled && scrolling && shown == null, closure)
            startPulse()
            val closureShown = shown?.reason == PauseReason.SCROLL
            if (status is ScrollStatus.Open) {
                if (closureShown) cancelCurrentLocked()
                if (closure.enabled) maybeWarn(status, scrolling && shown == null, context.service)
                return false
            }
            warned = false
            if (closureShown && overlay.isShowing) return true
            if (!closureShown && (!scrolling || isInsideExitGrace(lastExit, pkg, clock))) return false
            sessions.clear(pkg)
            val reopenAt = (status as? ScrollStatus.Closed)?.until?.atZone(clock.zoneId())?.toLocalTime()
            present(context, PauseStep(surface ?: shown?.surface, PauseReason.SCROLL, reopenAt = reopenAt))
            return true
        }

        private fun maybeWarn(status: ScrollStatus.Open, scrollInFront: Boolean, service: AccessibilityService) {
            if (status.remaining > ONE_MINUTE) warned = false
            if (!scrollInFront) return
            if (warned || status.remaining > ONE_MINUTE) return
            warned = true
            scrollNotice.show(service)
        }

        suspend fun stop(closure: ScrollClosure) {
            scrollGate.check(false, closure)
            cancel()
        }

        fun cancel() {
            job?.cancel()
            scrollGate.reset()
        }

        fun startPulse() {
            if (job?.isActive == true) return
            job = scope?.launch {
                while (isActive) {
                    delay(SCROLL_CHECK_MS)
                    mutex.withLock {
                        val currentService = service ?: return@withLock
                        val app = watched ?: return@withLock
                        val blockedByMode = currentRequest?.reason == PauseReason.MODE
                        if (modes.check(currentService, app)) return@withLock
                        if (blockedByMode) {
                            scope?.launch { recheck() }
                        } else if (app.packageName == currentPackage) {
                            contextFor(currentService, app)?.let { check(it) }
                        }
                    }
                }
            }
        }
    }

    private inner class ModeWatch {
        var unlockPending = false
        val asking get() = currentRequest?.kind == OverlayKind.WAKE_QUESTION && overlay.isShowing

        suspend fun keepsAsking(): Boolean = asking || (unlockPending && askIfAwake())

        suspend fun askIfAwake(): Boolean {
            unlockPending = false
            if (asking) return true
            if (!modeStore.readMode().questionDue(clock.now())) return false
            cancelCurrentLocked()
            val request = OverlayRequest(
                packageName = OWN_PACKAGE, appLabel = "", surface = null, message = "", durationSec = 0, allowContinue = false,
                reason = PauseReason.MODE, kind = OverlayKind.WAKE_QUESTION, modePhase = ModePhase.SLEEPING,
            )
            withContext(Dispatchers.Main.immediate) {
                overlay.show(request) { action, value -> onOverlayAction(request, action, value, null) }
            }
            if (overlay.isShowing) currentRequest = request
            return overlay.isShowing
        }

        suspend fun answer(action: PauseAction) {
            val now = clock.now()
            val firstHour = (latestConfig ?: configRepository.config.first()).settings.firstHourMinutes
            modeStore.updateMode {
                if (action == PauseAction.EXITED) it.wake(now, clock.zoneId(), firstHour) else it.dismissQuestion(now)
            }
            currentRequest = null
            withContext(Dispatchers.Main.immediate) { overlay.hide() }
            val currentService = service ?: return
            watched?.let { handleForeground(currentService, it) }
        }

        suspend fun check(service: AccessibilityService, app: ForegroundApp): Boolean {
            val packageName = app.packageName
            val config = latestConfig ?: configRepository.config.first().also { latestConfig = it }
            val mode = modeStore.readMode().active(clock.now())
            val looksInside = mode != null && ScrollApps.isPartial(packageName)
            val surface = if (looksInside) surfaceDetector.detect(service, packageName)?.type else null
            if (mode == null || !closedByMode(packageName, surface, config.settings.leisurePackagesOn(clock.today()))) {
                if (currentRequest?.reason == PauseReason.MODE) cancelCurrentLocked()
                return false
            }
            trackPackageChange(packageName)
            scroll.startPulse()
            if (isInsideExitGrace(lastExit, packageName, clock)) return true
            val shown = currentRequest?.takeIf { it.reason == PauseReason.MODE && overlay.isShowing }
            if (shown?.modePhase == mode.phase && shown.modeUntil == mode.endsAt) return true
            sessions.clear(packageName)
            val appConfig = appConfigFor(config, packageName) ?: AppConfig(packageName, labelOf(service, packageName))
            val step = PauseStep(surface.takeIf { it.isScrollSurface() }, PauseReason.MODE, modePhase = mode.phase, modeUntil = mode.endsAt)
            present(PauseContext(service, app, appConfig, config), step)
            return true
        }
    }

    private inner class PendingBackAction {
        private var pending: PendingBack? = null

        // "Leave Reels": Back is sent once the app is visible again under the closed pause.
        fun arm(packageName: String, until: Instant) {
            pending = PendingBack(packageName, until)
        }
        fun clear() {
            pending = null
        }

        suspend fun consume(service: AccessibilityService, packageName: String): Boolean {
            val current = pending ?: return false
            pending = null
            if (current.packageName != packageName || !clock.now().isBefore(current.until)) return false
            withContext(Dispatchers.Main.immediate) { homeNavigator.back(service) }
            lastExit = ExitMark(packageName, clock.now(), fromBack = true)
            scope?.launch {
                repeat(PIP_CLOSE_ATTEMPTS) {
                    delay(PIP_POLL_MS)
                    if (homeNavigator.dismissPictureInPicture(service, packageName)) return@launch
                }
            }
            return true
        }
    }

    private inner class SurfaceHideTimer {
        private var job: Job? = null

        fun cancel() {
            job?.cancel()
        }

        fun clear() {
            job?.cancel()
            job = null
        }

        fun schedule(packageName: String) {
            val request = currentRequest ?: return
            if (request.kind != OverlayKind.PAUSE || request.reason != PauseReason.SURFACE) return
            job?.cancel()
            job = scope?.launch {
                delay(SURFACE_HYSTERESIS_MS)
                mutex.withLock {
                    val current = currentRequest
                    if (currentPackage == packageName &&
                        current?.kind == OverlayKind.PAUSE &&
                        current.reason == PauseReason.SURFACE
                    ) {
                        cancelCurrentLocked()
                    }
                }
            }
        }
    }

    private fun record(request: OverlayRequest, action: PauseAction, duration: Int) {
        if (request.kind == OverlayKind.WAKE_QUESTION) return
        scope?.launch {
            pauseEventRepository.record(
                PauseEvent(clock.now(), request.packageName, request.surface, request.reason, action, duration),
            )
        }
    }

    private companion object {
        const val SURFACE_HYSTERESIS_MS = 1_500L
        const val SCROLL_CHECK_MS = 3_000L
        const val MIN_SESSION_MINUTES = 1
        const val MAX_SESSION_MINUTES = 10
        const val SECONDS_PER_MINUTE = 60
        val PENDING_BACK_WINDOW: Duration = Duration.ofMillis(2_500)
        val ONE_MINUTE: Duration = Duration.ofMinutes(1)
        const val PIP_POLL_MS = 100L
        const val PIP_CLOSE_ATTEMPTS = 15
    }
}

private const val OWN_PACKAGE = "com.raul.lockin"

private fun labelOf(service: AccessibilityService, packageName: String): String = runCatching {
    val info = service.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
    service.packageManager.getApplicationLabel(info).toString()
}.getOrDefault(packageName)

private fun sessionsAllowed(config: LockInConfig): Boolean = config.settings.strictness != Strictness.STRICT

// A budget block has no continue: replacing it would reopen on every event and dodge the limit.
private fun needsStrictReplacement(active: OverlayRequest, packageName: String): Boolean =
    active.packageName == packageName && active.kind == OverlayKind.PAUSE &&
        !active.reason.isBlock() && active.allowContinue && !active.holdToContinue

private fun isInsideExitGrace(exit: ExitMark?, packageName: String, clock: Clock): Boolean =
    exit != null && exit.packageName == packageName && Duration.between(exit.at, clock.now()) < EXIT_GRACE

// A budget or scroll block stays until the user leaves; never replace it with a surface pause.
private fun isCurrentBudgetBlock(request: OverlayRequest?, packageName: String): Boolean =
    request != null && request.packageName == packageName && request.reason.isBlock()

private fun OverlayRequest.isSurfaceExit() =
    (reason == PauseReason.SURFACE || reason == PauseReason.SCROLL || reason == PauseReason.MODE) && surface != null

// The picker and the expired-session pause stay until the user answers; a budget or scroll block still replaces them first.
private fun ownsOverlayUntilAnswered(request: OverlayRequest?, packageName: String): Boolean =
    request != null && request.packageName == packageName &&
        (request.kind != OverlayKind.PAUSE || request.reason == PauseReason.SESSION_EXPIRED)

private fun ownsAppOpenPause(request: OverlayRequest?, packageName: String): Boolean =
    request != null && request.packageName == packageName && request.reason == PauseReason.APP_OPEN

private fun messageFor(config: LockInConfig, turn: Int): String {
    val byTone = config.messages.filter { it.enabled }.groupBy { it.tone }
    val candidates = byTone[config.settings.messageTone] ?: byTone[MessageTone.DIRECT] ?: return "Un momento."
    return candidates[turn % candidates.size].text
}

private fun strictPause(context: PauseContext, surface: SurfaceType?, reason: PauseReason): PauseStep =
    PauseStep(surface, reason, durationSec = context.appConfig.pauseSeconds, allowContinue = true, holdToContinue = true)

private fun expiredPause(context: PauseContext): PauseStep = PauseStep(
    surface = null,
    reason = PauseReason.SESSION_EXPIRED,
    durationSec = context.appConfig.pauseSeconds,
    allowContinue = true,
    holdToContinue = !sessionsAllowed(context.lockInConfig),
)

private fun PauseDecision.Show.pauseStep(surface: SurfaceType?): PauseStep =
    PauseStep(surface, reason, OverlayKind.PAUSE, durationSec, allowContinue, holdToContinue)
