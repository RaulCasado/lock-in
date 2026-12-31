package com.raul.lockin.a11y.testing

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.raul.lockin.a11y.detection.SurfaceDetectionSource
import com.raul.lockin.a11y.overlay.OverlayPresenter
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.a11y.pause.HomeNavigator
import com.raul.lockin.a11y.pause.ScrollNotice
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.MetricsRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.data.repository.PauseEventRepository
import com.raul.lockin.core.data.repository.ScrollStateStore
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.SurfaceDetection
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.grayscale.GrayscaleController
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class TestClock(var instant: Instant = Instant.parse("2026-11-14T10:00:00Z"), val zone: ZoneId = ZoneId.of("Europe/Madrid")) : Clock {
    var automatic = true
    override fun now(): Instant = instant
    override fun zoneId(): ZoneId = zone
    override fun isAutomatic(): Boolean = automatic
}

class FakeScrollStateStore(initial: ScrollState = ScrollState()) : ScrollStateStore {
    var state: ScrollState = initial
        private set
    var saves = 0
        private set

    override suspend fun read(): ScrollState = state

    override suspend fun save(state: ScrollState) {
        this.state = state
        saves += 1
    }
}

class FakeModeStateStore(initial: ModeState = ModeState()) : ModeStateStore {
    private val flow = MutableStateFlow(initial)
    var value: ModeState
        get() = flow.value
        set(state) {
            flow.value = state
        }

    override val mode: Flow<ModeState> get() = flow

    var reads = 0
        private set

    override suspend fun readMode(): ModeState = flow.value.also { reads += 1 }

    override suspend fun updateMode(transform: (ModeState) -> ModeState) {
        flow.value = transform(flow.value)
    }
}

class FakeConfigRepository(
    initial: LockInConfig = LockInConfig(
        settings = AppSettings(),
        messages = DefaultMessages.all,
        appConfigs = emptyList(),
    ),
) : ConfigRepository {
    private val state = MutableStateFlow(initial)
    override val config: Flow<LockInConfig> = state.asStateFlow()
    override val settings: Flow<AppSettings> = state.map { it.settings }
    override val onboardingDone: Flow<Boolean> = state.map { it.onboardingDone }
    override val corruption: StateFlow<Boolean> = MutableStateFlow(false)
    val current: LockInConfig get() = state.value

    override suspend fun latest(): LockInConfig = state.value

    override suspend fun completeOnboarding(
        preset: Preset,
        apps: List<com.raul.lockin.core.platform.apps.InstalledApp>,
        scrollEnabled: Boolean,
    ) {
        state.update { it.copy(onboardingDone = true, settings = it.settings.copy(preset = preset)) }
    }

    override suspend fun setPreset(preset: Preset) = updateSettings { it.copy(preset = preset) }

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        state.update { it.copy(settings = transform(it.settings)) }
    }

    override suspend fun updateAppConfigs(transform: (List<AppConfig>) -> List<AppConfig>) {
        state.update { it.copy(appConfigs = transform(it.appConfigs)) }
    }

    override suspend fun updateMessages(transform: (List<Message>) -> List<Message>) {
        state.update { it.copy(messages = transform(it.messages)) }
    }

    override suspend fun saveWeeklyReview(review: WeeklyReview) {
        state.update { it.copy(weeklyReviews = it.weeklyReviews + review) }
    }

    override fun dismissCorruption() = Unit
}

class FakeImportStateStore(initial: Instant? = null) : ImportStateStore {
    private val value = MutableStateFlow(initial)
    override val lastImport: Flow<Instant?> = value
    override val discardBefore: Flow<Instant?> = flowOf(null)
    override val metricsFingerprint: Flow<String?> = flowOf(null)

    override suspend fun setLastImport(instant: Instant) {
        value.value = instant
    }

    override suspend fun setMetricsFingerprint(value: String) = Unit

    override suspend fun markReset(instant: Instant) = Unit
}

/**
 * Stands in for the UsageStats import, the edge of the system: [onImport] plays what the import
 * would find (new metrics and the new cursor).
 */
class FakeUsageImporter : UsageImporter {
    var onImport: suspend () -> Unit = {}
    var calls = 0
        private set

    override suspend fun import(): ImportResult {
        calls += 1
        onImport()
        return ImportResult.UpToDate
    }
}

class FakeMetricsRepository(initial: DailyMetrics? = null) : MetricsRepository {
    var metrics: DailyMetrics? = initial
    override fun observeDay(date: LocalDate): Flow<DailyMetrics?> = flowOf(metrics?.takeIf { it.date == date })
    override fun observeRange(start: LocalDate, end: LocalDate): Flow<List<DailyMetrics>> =
        flowOf(listOfNotNull(metrics).filter { !it.date.isBefore(start) && !it.date.isAfter(end) })

    override fun observeFirstObservedBefore(date: LocalDate, limit: Int): Flow<List<DailyMetrics>> =
        flowOf(listOfNotNull(metrics).filter { it.date.isBefore(date) && it.hasObservedData }.sortedBy { it.date }.take(limit))

    override suspend fun getDay(date: LocalDate): DailyMetrics? = metrics?.takeIf { it.date == date }
}

class FakePauseEventRepository : PauseEventRepository {
    val events = mutableListOf<PauseEvent>()
    override suspend fun record(event: PauseEvent) {
        events += event
    }

    override fun observeSince(from: Instant): Flow<List<PauseEvent>> = flowOf(events.filter { !it.timestamp.isBefore(from) })
}

class FakeOverlayPresenter : OverlayPresenter {
    var request: OverlayRequest? = null

    @Volatile
    var showing: Boolean = false
    private var callback: ((PauseAction, Int) -> Unit)? = null
    var hideCalls = 0

    override val isShowing: Boolean get() = showing

    override fun attach(context: Context) = Unit

    override fun show(request: OverlayRequest, onAction: (PauseAction, Int) -> Unit) {
        this.request = request
        this.callback = onAction
        showing = true
    }

    override fun hide() {
        showing = false
        hideCalls += 1
    }

    override fun detach() {
        showing = false
        request = null
        callback = null
    }

    /** The pause screen stays up after a tap; the coordinator decides what replaces or hides it. */
    fun click(action: PauseAction, value: Int = 10) {
        callback?.invoke(action, value)
    }

    /** Simulates the screen disappearing without the coordinator asking (system, task removal). */
    fun lose() {
        showing = false
    }
}

class FakeSurfaceDetector(var detection: SurfaceDetection? = null) : SurfaceDetectionSource {
    var calls = 0
    override suspend fun detect(service: AccessibilityService, packageName: String): SurfaceDetection? {
        calls += 1
        return detection
    }
}

class FakeGrayscaleController : GrayscaleController {
    var gray = false
        private set
    var forgetCalls = 0
        private set
    private var scroll = false

    override suspend fun set(gray: Boolean) {
        scroll = gray
        this.gray = gray
    }

    override suspend fun restore() {
        if (!scroll) gray = false
    }

    override fun forgetScroll() {
        scroll = false
        forgetCalls += 1
    }
}

class FakeRulesSource(private val rules: Map<String, AppSurfaceRules> = emptyMap()) : SurfaceRulesSource {
    override suspend fun rulesFor(packageName: String): AppSurfaceRules? = rules[packageName]
    override suspend fun all(): List<AppSurfaceRules> = rules.values.toList()
}

class FakeUsageEventReader(private val interactive: Boolean = true, private val permission: Boolean = true) : UsageEventReader {
    override fun isPermissionGranted(): Boolean = permission
    override fun isUserUnlocked(): Boolean = true
    override fun isScreenInteractive(): Boolean = interactive
    override fun readEvents(begin: Instant, end: Instant) = emptyList<com.raul.lockin.core.model.usage.UsageEvent>()
}

class FakeHomeNavigator : HomeNavigator {
    var calls = 0
    var backCalls = 0
    override fun goHome(service: AccessibilityService) {
        calls += 1
    }

    override fun back(service: AccessibilityService) {
        backCalls += 1
    }

    override fun dismissPictureInPicture(service: AccessibilityService, packageName: String): Boolean = false
}

class FakeScrollNotice : ScrollNotice {
    var calls = 0
        private set

    override fun show(service: AccessibilityService) {
        calls += 1
    }
}

fun surface(type: SurfaceType = SurfaceType.REELS): SurfaceDetection = SurfaceDetection(type)
