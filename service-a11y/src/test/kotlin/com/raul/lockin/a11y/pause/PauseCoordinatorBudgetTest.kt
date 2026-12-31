package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Instant
import java.util.concurrent.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseCoordinatorBudgetTest : PauseCoordinatorHarness() {

    @Test
    fun `a visit that started before local midnight does not count yesterday against today`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM, budget = 10, disabledSurfaces = listOf(SurfaceType.REELS)))
        // 23:50 in Europe/Madrid; Instagram normal so no scroll closure interrupts the visit.
        harness.clock.instant = Instant.parse("2026-11-14T22:50:00Z")
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        assertThat(harness.overlay.isShowing).isFalse()

        // 00:05 local next day: only the 5 min since local midnight count against the 10 min budget.
        harness.clock.instant = Instant.parse("2026-11-14T23:05:00Z")
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
    }

    @Test
    fun `an app marked as leisure today spends the shared budget`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(
                date = today,
                appUsage = listOf(AppUsage(TIKTOK, 1_800), AppUsage(YOUTUBE, 1_800)),
            ),
            leisureBudget = 60,
            leisurePackages = listOf(TIKTOK),
        )
        harness.importStateStore.setLastImport(harness.clock.now())
        harness.configRepository.updateSettings { it.withLeisure(YOUTUBE, counts = true, today = today) }

        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
    }

    @Test
    fun `changing the leisure package list releases the shared exhausted mark`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(
                date = today,
                appUsage = listOf(AppUsage(TIKTOK, 1_800), AppUsage(YOUTUBE, 1_800)),
            ),
            leisureBudget = 60,
            leisurePackages = listOf(TIKTOK, YOUTUBE),
        )
        harness.importStateStore.setLastImport(harness.clock.now())
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        harness.configRepository.updateSettings { it.copy(leisurePackages = listOf(TIKTOK)) }
        runCurrent()
        harness.clock.instant = harness.clock.now().plusSeconds(5)
        harness.coordinator.onForeground(service, ForegroundApp(LAUNCHER, null))
        harness.clock.instant = harness.clock.now().plusSeconds(5)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
        assertThat(harness.overlay.request!!.allowContinue).isTrue()
    }

    @Test
    fun `choosing time after another app came forward leaves the first app unblocked`() = runTest(dispatcher) {
        val harness = harness(
            app(YOUTUBE, budget = 10, mode = BlockMode.WHOLE_APP),
            second = app(INSTAGRAM, mode = BlockMode.WHOLE_APP),
        )
        val start = harness.clock.now()
        harness.importStateStore.setLastImport(start)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)

        harness.overlay.click(PauseAction.SESSION_STARTED, 5)
        harness.clock.instant = start.plusSeconds(15)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        harness.clock.instant = start.plusSeconds(700)
        advanceTimeBy(300_001)
        runCurrent()

        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isFalse()
        assertThat(harness.overlay.request!!.packageName).isEqualTo(INSTAGRAM)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)

        harness.clock.instant = harness.clock.now().plusSeconds(15)
        harness.coordinator.onForeground(service, ForegroundApp(LAUNCHER, null))
        harness.clock.instant = harness.clock.now().plusSeconds(15)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
        assertThat(harness.overlay.request!!.allowContinue).isTrue()
    }

    @Test
    fun `a failing import still decides the budget with the stored data`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK, budget = 45, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 2_760))),
        )
        harness.importStateStore.setLastImport(Instant.parse("2026-11-14T07:00:00Z"))
        harness.importer.onImport = { throw IllegalStateException("import failed") }

        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.importer.calls).isEqualTo(1)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()
    }

    @Test
    fun `a cancelled import is always rethrown`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, budget = 45, mode = BlockMode.WHOLE_APP))
        harness.importStateStore.setLastImport(Instant.parse("2026-11-14T07:00:00Z"))
        val cancellation = CancellationException("cancelled")
        harness.importer.onImport = { throw cancellation }

        try {
            harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
            throw AssertionError("Expected CancellationException")
        } catch (expected: CancellationException) {
            assertThat(expected).isSameInstanceAs(cancellation)
        }
    }

    private companion object {
        const val YOUTUBE = "com.google.android.youtube"
        const val INSTAGRAM = "com.instagram.android"
        const val TIKTOK = "com.zhiliaoapp.musically"
        const val LAUNCHER = "com.example.launcher"
    }
}
