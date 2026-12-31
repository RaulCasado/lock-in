package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.testing.FakeConfigRepository
import com.raul.lockin.a11y.testing.FakeGrayscaleController
import com.raul.lockin.a11y.testing.FakeHomeNavigator
import com.raul.lockin.a11y.testing.FakeImportStateStore
import com.raul.lockin.a11y.testing.FakeMetricsRepository
import com.raul.lockin.a11y.testing.FakeModeStateStore
import com.raul.lockin.a11y.testing.FakeOverlayPresenter
import com.raul.lockin.a11y.testing.FakePauseEventRepository
import com.raul.lockin.a11y.testing.FakeRulesSource
import com.raul.lockin.a11y.testing.FakeScrollNotice
import com.raul.lockin.a11y.testing.FakeScrollStateStore
import com.raul.lockin.a11y.testing.FakeSurfaceDetector
import com.raul.lockin.a11y.testing.FakeUsageEventReader
import com.raul.lockin.a11y.testing.FakeUsageImporter
import com.raul.lockin.a11y.testing.TestClock
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.pause.BudgetTracker
import com.raul.lockin.core.domain.pause.PausePolicy
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.FallbackMode
import com.raul.lockin.core.model.rules.SurfaceType
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseBudgetMatrixTest {

    private val service: AccessibilityService = mockk(relaxed = true)
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `budget decisions hold for every block type limit and state`() = runTest(dispatcher) {
        for (block in BLOCK_CASES) {
            for (limit in LIMIT_CASES) {
                for (state in BudgetCase.entries) {
                    runCase(block, limit, state)
                }
            }
        }
    }

    private suspend fun TestScope.runCase(block: BlockCase, limit: LimitCase, state: BudgetCase) {
        val label = "${block.label} / ${limit.label} / ${state.label}"
        val clock = TestClock()
        val today = clock.today()
        val appConfig = AppConfig(
            packageName = TARGET,
            label = "Target",
            enabled = true,
            pauseEnabled = true,
            pauseSeconds = PAUSE_SECONDS,
            dailyBudgetMinutes = if (limit.type == LimitType.APP) BUDGET_MINUTES else null,
            blockMode = block.blockMode,
            fallbackBlockWholeApp = false,
            disabledSurfaces = emptyList(),
        )
        val settings = AppSettings(
            leisureBudgetMinutes = if (limit.type == LimitType.LEISURE) BUDGET_MINUTES else null,
            leisurePackages = LEISURE_PACKAGES,
        )
        val overlay = FakeOverlayPresenter()
        val events = FakePauseEventRepository()
        val home = FakeHomeNavigator()
        val rules = FakeRulesSource(
            mapOf(appConfig.packageName to AppSurfaceRules(appConfig.packageName, fallback = FallbackMode.SURFACES)),
        )
        val detector = FakeSurfaceDetector(block.surface?.let { surface(it) })
        val usedSeconds = if (state == BudgetCase.REMAINING) REMAINING_SECONDS else EXHAUSTED_SECONDS
        val metrics = DailyMetrics(
            date = today,
            appUsage = appUsageFor(limit.type, usedSeconds),
        )
        val metricsRepository = FakeMetricsRepository(metrics)
        val importStateStore = FakeImportStateStore(clock.now())
        val configRepository = FakeConfigRepository(
            LockInConfig(
                settings = settings,
                messages = DefaultMessages.all,
                appConfigs = listOf(appConfig),
            ),
        )
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val budgetGate = BudgetGate(
            metricsRepository = metricsRepository,
            importStateStore = importStateStore,
            usageImporter = FakeUsageImporter(),
            budgetTracker = BudgetTracker(),
            clock = clock,
        )
        val coordinator = PauseCoordinator(
            overlay = overlay,
            configRepository = configRepository,
            pauseEventRepository = events,
            surfaceDetector = detector,
            rulesSource = rules,
            usageEventReader = FakeUsageEventReader(),
            budgetGate = budgetGate,
            policy = PausePolicy(),
            homeNavigator = home,
            clock = clock,
            scrollGate = ScrollGate(FakeScrollStateStore(), clock, FakeGrayscaleController()),
            scrollNotice = FakeScrollNotice(),
            modeStore = FakeModeStateStore(),
        )
        coordinator.start(scope)
        try {
            coordinator.onForeground(service, ForegroundApp(TARGET, null))
            runCurrent()
            if (state == BudgetCase.REMAINING) {
                assertNormalPause(label, block, overlay)
            } else {
                assertBudgetBlock(label, overlay)
                if (state == BudgetCase.EXHAUSTED_AFTER_EXIT) {
                    assertBlockSurvivesLeaving(label, coordinator, overlay, events, home, clock)
                }
            }
        } finally {
            scope.cancel()
        }
    }

    private fun assertNormalPause(label: String, block: BlockCase, overlay: FakeOverlayPresenter) {
        assertWithMessage("$label: normal pause should be showing").that(overlay.isShowing).isTrue()
        val request = overlay.request!!
        val expectedReason = if (block.blockMode == BlockMode.WHOLE_APP) PauseReason.APP_OPEN else PauseReason.SURFACE
        assertWithMessage("$label: normal pause reason").that(request.reason).isEqualTo(expectedReason)
        assertWithMessage("$label: normal pause surface").that(request.surface).isEqualTo(block.surface)
        assertWithMessage("$label: normal pause allows continue").that(request.allowContinue).isTrue()
        assertWithMessage("$label: normal pause is not strict").that(request.holdToContinue).isFalse()
        assertWithMessage("$label: normal pause keeps the full countdown")
            .that(request.durationSec).isEqualTo(PAUSE_SECONDS)
    }

    private fun assertBudgetBlock(label: String, overlay: FakeOverlayPresenter) {
        assertWithMessage("$label: budget block should be showing").that(overlay.isShowing).isTrue()
        val request = overlay.request!!
        assertWithMessage("$label: budget block reason").that(request.reason).isEqualTo(PauseReason.BUDGET)
        assertWithMessage("$label: budget block never offers continue").that(request.allowContinue).isFalse()
        assertWithMessage("$label: budget block ignores strict hold").that(request.holdToContinue).isFalse()
        assertWithMessage("$label: budget block keeps the full countdown")
            .that(request.durationSec).isEqualTo(PAUSE_SECONDS)
    }

    private suspend fun TestScope.assertBlockSurvivesLeaving(
        label: String,
        coordinator: PauseCoordinator,
        overlay: FakeOverlayPresenter,
        events: FakePauseEventRepository,
        home: FakeHomeNavigator,
        clock: TestClock,
    ) {
        overlay.click(PauseAction.EXITED)
        runCurrent()
        assertWithMessage("$label: leaving closes the block").that(overlay.isShowing).isFalse()
        assertWithMessage("$label: leaving goes home").that(home.calls).isEqualTo(1)
        assertWithMessage("$label: leaving a budget block records BLOCKED")
            .that(events.events.last().action).isEqualTo(PauseAction.BLOCKED)

        clock.instant = clock.now().plusSeconds(3)
        coordinator.onForeground(service, ForegroundApp(TARGET, null))
        runCurrent()

        assertBudgetBlock("$label after returning", overlay)
        assertWithMessage("$label: returning does not start a session")
            .that(events.events.none { it.action == PauseAction.SESSION_STARTED }).isTrue()
    }

    private fun appUsageFor(type: LimitType, seconds: Long): List<AppUsage> = when (type) {
        LimitType.APP -> listOf(AppUsage(TARGET, seconds))
        LimitType.LEISURE -> listOf(AppUsage(TARGET, seconds / 2), AppUsage(OTHER, seconds - seconds / 2))
    }

    private enum class BudgetCase(val label: String) {
        REMAINING("time remains"),
        EXHAUSTED("exhausted"),
        EXHAUSTED_AFTER_EXIT("exhausted, leave and return"),
    }

    private enum class LimitType { APP, LEISURE }

    private data class BlockCase(
        val label: String,
        val blockMode: BlockMode,
        val surface: SurfaceType?,
    )

    private data class LimitCase(val label: String, val type: LimitType)

    private companion object {
        const val TARGET = "com.example.target"
        const val OTHER = "com.example.other"
        const val PAUSE_SECONDS = 10
        const val BUDGET_MINUTES = 30
        const val REMAINING_SECONDS = 20 * 60L
        const val EXHAUSTED_SECONDS = BUDGET_MINUTES * 60L
        val LEISURE_PACKAGES = listOf(TARGET, OTHER)
        val BLOCK_CASES = listOf(
            BlockCase("whole app", BlockMode.WHOLE_APP, null),
            BlockCase("Reels only", BlockMode.SURFACE, SurfaceType.REELS),
            BlockCase("Shorts only", BlockMode.SURFACE, SurfaceType.SHORTS),
        )
        val LIMIT_CASES = listOf(
            LimitCase("per-app limit", LimitType.APP),
            LimitCase("shared leisure limit", LimitType.LEISURE),
        )
    }
}
