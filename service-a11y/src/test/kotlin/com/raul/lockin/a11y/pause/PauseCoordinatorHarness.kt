package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import com.raul.lockin.a11y.detection.SurfaceDetectionSource
import com.raul.lockin.a11y.rules.SurfaceRulesSource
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
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.pause.BudgetTracker
import com.raul.lockin.core.domain.pause.PausePolicy
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.FallbackMode
import com.raul.lockin.core.model.rules.SurfaceDetection
import com.raul.lockin.core.model.rules.SurfaceType
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

data class SurfaceDeps(val detector: SurfaceDetectionSource, val rules: SurfaceRulesSource)

@OptIn(ExperimentalCoroutinesApi::class)
open class PauseCoordinatorHarness {

    protected val service: AccessibilityService = mockk(relaxed = true)
    protected val today: LocalDate = LocalDate.of(2026, 11, 14)
    protected val dispatcher = StandardTestDispatcher()
    protected var homeNavigatorOverride: HomeNavigator? = null
    protected var surfaceOverride: SurfaceDeps? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    protected fun TestScope.harness(
        first: AppConfig,
        second: AppConfig? = null,
        detection: SurfaceDetection? = null,
        metrics: DailyMetrics? = null,
        fallback: FallbackMode = FallbackMode.SURFACES,
        strictness: Strictness = Strictness.BALANCED,
        leisureBudget: Int? = null,
        leisurePackages: List<String>? = null,
        scrollStore: FakeScrollStateStore = FakeScrollStateStore(),
    ): Harness {
        val modeStore = FakeModeStateStore()
        val baseSettings = AppSettings(
            strictness = strictness,
            leisureBudgetMinutes = leisureBudget,
            scroll = ScrollClosure(enabled = true),
        )
        val config = LockInConfig(
            settings = leisurePackages?.let { baseSettings.copy(leisurePackages = it) } ?: baseSettings,
            messages = DefaultMessages.all,
            appConfigs = listOfNotNull(first, second),
        )
        val overlay = FakeOverlayPresenter()
        val events = FakePauseEventRepository()
        val home = FakeHomeNavigator()
        val notice = FakeScrollNotice()
        val grayscale = FakeGrayscaleController()
        val rules = surfaceOverride?.rules ?: FakeRulesSource(
            listOfNotNull(first, second).associate { it.packageName to AppSurfaceRules(it.packageName, fallback = fallback) },
        )
        val clock = TestClock()
        val detector = FakeSurfaceDetector(detection)
        val metricsRepository = FakeMetricsRepository(metrics)
        val importStateStore = FakeImportStateStore()
        val importer = FakeUsageImporter()
        val configRepository = FakeConfigRepository(config)
        val budgetGate = BudgetGate(
            metricsRepository = metricsRepository,
            importStateStore = importStateStore,
            usageImporter = importer,
            budgetTracker = BudgetTracker(),
            clock = clock,
        )
        val coordinator = PauseCoordinator(
            overlay = overlay,
            configRepository = configRepository,
            pauseEventRepository = events,
            surfaceDetector = surfaceOverride?.detector ?: detector,
            rulesSource = rules,
            usageEventReader = FakeUsageEventReader(),
            budgetGate = budgetGate,
            policy = PausePolicy(),
            homeNavigator = homeNavigatorOverride ?: home,
            clock = clock,
            scrollGate = ScrollGate(scrollStore, clock, grayscale),
            scrollNotice = notice,
            modeStore = modeStore,
        )
        coordinator.start(backgroundScope)
        return Harness(
            coordinator, overlay, events, home, clock, detector, metricsRepository, importStateStore, importer, configRepository,
            scrollStore, notice, grayscale, modeStore,
        )
    }

    protected fun app(
        packageName: String,
        budget: Int? = null,
        mode: BlockMode = BlockMode.SURFACE,
        disabledSurfaces: List<SurfaceType> = emptyList(),
    ) = AppConfig(
        packageName = packageName,
        label = packageName,
        enabled = true,
        pauseEnabled = true,
        pauseSeconds = 10,
        dailyBudgetMinutes = budget,
        blockMode = mode,
        fallbackBlockWholeApp = false,
        disabledSurfaces = disabledSurfaces,
    )

    protected data class Harness(
        val coordinator: PauseCoordinator,
        val overlay: FakeOverlayPresenter,
        val events: FakePauseEventRepository,
        val home: FakeHomeNavigator,
        val clock: TestClock,
        val detector: FakeSurfaceDetector,
        val metricsRepository: FakeMetricsRepository,
        val importStateStore: FakeImportStateStore,
        val importer: FakeUsageImporter,
        val configRepository: FakeConfigRepository,
        val scrollStore: FakeScrollStateStore,
        val notice: FakeScrollNotice,
        val grayscale: FakeGrayscaleController,
        val modeStore: FakeModeStateStore,
    )
}

internal fun PauseCoordinator.currentPackageForTesting(): String? = currentPackage

internal fun PauseCoordinator.hasSessionForTesting(packageName: String): Boolean = sessions.contains(packageName)
