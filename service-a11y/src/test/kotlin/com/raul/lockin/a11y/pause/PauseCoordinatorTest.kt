package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.a11y.testing.FakeOverlayPresenter
import com.raul.lockin.a11y.testing.FakePauseEventRepository
import com.raul.lockin.a11y.testing.FakeSurfaceDetector
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.FallbackMode
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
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
class PauseCoordinatorTest : PauseCoordinatorHarness() {

    @Test
    fun `unconfigured package hides the overlay and clears the previous app`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.coordinator.currentPackageForTesting()).isEqualTo(YOUTUBE)

        harness.coordinator.onForeground(service, ForegroundApp("com.google.android.dialer", null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.coordinator.currentPackageForTesting()).isNull()
        assertThat(harness.events.events.map { it.action })
            .containsExactly(PauseAction.SHOWN, PauseAction.CANCELLED)
            .inOrder()
    }

    @Test
    fun `budget zero close goes home records blocked and reappears on reopen`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, budget = 0))

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.home.calls).isEqualTo(1)
        assertThat(harness.events.events.last().action).isEqualTo(PauseAction.BLOCKED)

        harness.clock.instant = harness.clock.now().plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(2)
    }

    @Test
    fun `exhausted budget is a real block`() = runTest(dispatcher) {
        val metrics = DailyMetrics(
            date = today,
            appUsage = listOf(AppUsage(YOUTUBE, 1_800)),
        )
        val harness = harness(app(YOUTUBE, budget = 30), metrics = metrics)

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()
    }

    @Test
    fun `a stale import is refreshed before the budget decides`() = runTest(dispatcher) {
        // A stale import says 20 min of TikTok while the real usage is already 46 min.
        val harness = harness(
            app(TIKTOK, budget = 45, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 1_200))),
        )
        harness.importStateStore.setLastImport(Instant.parse("2026-11-14T07:00:00Z"))
        harness.importer.onImport = {
            harness.metricsRepository.metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 2_760)))
            harness.importStateStore.setLastImport(Instant.parse("2026-11-14T09:59:00Z"))
        }

        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.importer.calls).isEqualTo(1)
    }

    @Test
    fun `a failing import is retried at most once a minute`() = runTest(dispatcher) {
        // Every accessibility event checks the budget; importing on each one would hammer the database.
        val harness = harness(app(TIKTOK, budget = 45, mode = BlockMode.WHOLE_APP))
        val start = harness.clock.now()

        for (second in listOf(0L, 10L, 59L, 61L)) {
            harness.clock.instant = start.plusSeconds(second)
            harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        }

        assertThat(harness.importer.calls).isEqualTo(2)
    }

    @Test
    fun `a budget used up during the visit still blocks when the app is reopened`() = runTest(dispatcher) {
        // The import is 2 min old, so it is fresh and lacks those 2 min: 43 min imported + 2 min live.
        val harness = harness(
            app(TIKTOK, budget = 45, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 2_580))),
        )
        val start = harness.clock.now()
        harness.importStateStore.setLastImport(start)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 5)
        runCurrent()
        harness.clock.instant = start.plusSeconds(120)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        harness.clock.instant = start.plusSeconds(125)
        harness.coordinator.onForeground(service, ForegroundApp(LAUNCHER, null))
        harness.clock.instant = start.plusSeconds(130)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()
    }

    @Test
    fun `a shared leisure budget used up during the visit still blocks when reopened`() = runTest(dispatcher) {
        // 58 min of YouTube imported + 2 min of TikTok live = the 60 min shared; TikTok has no own limit.
        val harness = harness(
            app(TIKTOK, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(YOUTUBE, 3_480))),
            leisureBudget = 60,
            leisurePackages = listOf(TIKTOK, YOUTUBE),
        )
        val start = harness.clock.now()
        harness.importStateStore.setLastImport(start)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 5)
        runCurrent()
        harness.clock.instant = start.plusSeconds(120)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        harness.clock.instant = start.plusSeconds(125)
        harness.coordinator.onForeground(service, ForegroundApp(LAUNCHER, null))
        harness.clock.instant = start.plusSeconds(130)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
    }

    @Test
    fun `raising the limit after it was used up lets the app open again`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK, budget = 45, mode = BlockMode.WHOLE_APP),
            metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 2_700))),
        )
        harness.importStateStore.setLastImport(harness.clock.now())
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        harness.configRepository.updateAppConfigs(listOf(app(TIKTOK, budget = 60, mode = BlockMode.WHOLE_APP)))
        runCurrent()
        harness.coordinator.onForeground(service, ForegroundApp(LAUNCHER, null))
        harness.clock.instant = harness.clock.now().plusSeconds(5)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
    }

    @Test
    fun `leaving the pause and switching straight back shows the pause again`() = runTest(dispatcher) {
        // "Salir" then the recent-apps gesture must not give a short TikTok visit with no pause.
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        harness.clock.instant = harness.clock.now().plusMillis(800)
        harness.coordinator.onForeground(service, ForegroundApp(LAUNCHER, null))
        harness.clock.instant = harness.clock.now().plusMillis(1_200)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(2)
    }

    @Test
    fun `the home transition after leaving does not flash the pause again`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        // TikTok still sends events while GLOBAL_ACTION_HOME animates, before the launcher shows.
        harness.clock.instant = harness.clock.now().plusMillis(500)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(1)
    }

    @Test
    fun `shared leisure budget blocks an app once all leisure time adds up`() = runTest(dispatcher) {
        // 20 min of TikTok and 15 min of one game: the other game has no own limit, but the shared hour is gone.
        val metrics = DailyMetrics(
            date = today,
            appUsage = listOf(AppUsage(TIKTOK, 1_200), AppUsage(JUEGO, 900), AppUsage(OTRO_JUEGO, 1_500)),
        )
        val harness = harness(
            app(OTRO_JUEGO, mode = BlockMode.WHOLE_APP),
            metrics = metrics,
            leisureBudget = 60,
            leisurePackages = listOf(TIKTOK, JUEGO, OTRO_JUEGO),
        )

        harness.coordinator.onForeground(service, ForegroundApp(OTRO_JUEGO, null))

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()
    }

    @Test
    fun `shared leisure budget leaves a normal pause while time remains`() = runTest(dispatcher) {
        val metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 1_200), AppUsage(JUEGO, 900)))
        val harness = harness(
            app(OTRO_JUEGO, mode = BlockMode.WHOLE_APP),
            metrics = metrics,
            leisureBudget = 60,
            leisurePackages = listOf(TIKTOK, JUEGO, OTRO_JUEGO),
        )

        harness.coordinator.onForeground(service, ForegroundApp(OTRO_JUEGO, null))

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
        assertThat(harness.overlay.request!!.allowContinue).isTrue()
    }

    @Test
    fun `shared leisure budget never blocks an app outside the leisure list`() = runTest(dispatcher) {
        val metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(TIKTOK, 7_200)))
        val harness = harness(
            app(OTRO_JUEGO, mode = BlockMode.WHOLE_APP),
            metrics = metrics,
            leisureBudget = 60,
            leisurePackages = listOf(TIKTOK),
        )

        harness.coordinator.onForeground(service, ForegroundApp(OTRO_JUEGO, null))

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
    }

    @Test
    fun `disabled surface does not show overlay and enabled surface does`() = runTest(dispatcher) {
        val harness = harness(
            app(INSTAGRAM, disabledSurfaces = listOf(com.raul.lockin.core.model.rules.SurfaceType.REELS)),
            detection = surface(),
        )

        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        assertThat(harness.overlay.isShowing).isFalse()

        val enabled = harness(app(INSTAGRAM), detection = surface())
        enabled.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(enabled.overlay.isShowing).isTrue()
        assertThat(enabled.events.events.single().surface)
            .isEqualTo(com.raul.lockin.core.model.rules.SurfaceType.REELS)
    }

    @Test
    fun `fallback off and surfaces only do not pause when no surface matches`() = runTest(dispatcher) {
        val off = harness(app(INSTAGRAM), fallback = FallbackMode.OFF, detection = null)
        off.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        assertThat(off.overlay.isShowing).isFalse()

        val surfaces = harness(app(INSTAGRAM), fallback = FallbackMode.SURFACES, detection = null)
        surfaces.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        assertThat(surfaces.overlay.isShowing).isFalse()
    }

    @Test
    fun `fallback whole app pauses only when no surface matches`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), fallback = FallbackMode.WHOLE_APP, detection = null)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)

        val detected = harness(app(INSTAGRAM), fallback = FallbackMode.WHOLE_APP, detection = surface())
        detected.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        assertThat(detected.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)
    }

    @Test
    fun `whole app block mode ignores detection`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM, mode = BlockMode.WHOLE_APP), detection = surface())
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
    }

    @Test
    fun `strict mode keeps a budget block as it is on repeated events`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, budget = 0), strictness = Strictness.STRICT)

        repeat(3) {
            harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
            runCurrent()
        }

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()
        assertThat(harness.overlay.request!!.holdToContinue).isFalse()
        assertThat(harness.overlay.hideCalls).isEqualTo(0)
        assertThat(harness.events.events.map { it.action }).containsExactly(PauseAction.SHOWN)
    }

    @Test
    fun `repeated events do not duplicate shown or cancelled rows`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.events.events.map { it.action }).containsExactly(PauseAction.SHOWN)
    }

    @Test
    fun `switching directly between configured apps replaces the overlay`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP), second = app(INSTAGRAM, mode = BlockMode.WHOLE_APP))

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()

        assertThat(harness.overlay.request!!.packageName).isEqualTo(INSTAGRAM)
        assertThat(harness.events.events.map { it.action })
            .containsExactly(PauseAction.SHOWN, PauseAction.CANCELLED, PauseAction.SHOWN)
            .inOrder()
    }

    @Test
    fun `surface changes refresh the overlay without hiding it`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), detection = surface())
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.hideCalls).isEqualTo(0)

        harness.detector.detection = surface(com.raul.lockin.core.model.rules.SurfaceType.STORIES)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()

        assertThat(harness.overlay.hideCalls).isEqualTo(0)
        assertThat(harness.overlay.request!!.surface)
            .isEqualTo(com.raul.lockin.core.model.rules.SurfaceType.STORIES)
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(1)
    }

    @Test
    fun `continue opens the timed session picker`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))

        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()

        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.events.events.map { it.action })
            .containsExactly(PauseAction.SHOWN, PauseAction.CONTINUED, PauseAction.SHOWN)
            .inOrder()
    }

    @Test
    fun `active session suppresses pauses until it expires then asks to continue`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), detection = surface())
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isTrue()
        assertThat(harness.detector.calls).isEqualTo(1)

        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.detector.calls).isEqualTo(2)

        advanceTimeBy(60_001)
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.PAUSE)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SESSION_EXPIRED)
        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isFalse()

        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)
        assertThat(harness.events.events.map { it.action }).contains(PauseAction.SESSION_STARTED)
    }

    @Test
    fun `expired session pause counts the whole pause without holding and close goes home`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()
        advanceTimeBy(60_001)
        runCurrent()

        val request = harness.overlay.request!!
        assertThat(request.kind).isEqualTo(OverlayKind.PAUSE)
        assertThat(request.reason).isEqualTo(PauseReason.SESSION_EXPIRED)
        assertThat(request.durationSec).isEqualTo(10)
        assertThat(request.allowContinue).isTrue()
        assertThat(request.holdToContinue).isFalse()

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.home.calls).isEqualTo(1)
        assertThat(harness.events.events.last().action).isEqualTo(PauseAction.EXITED)
    }

    @Test
    fun `expired session pause ignores the same app notices without changing or resetting it`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), detection = surface())
        startOneMinuteSession(harness.coordinator, harness.overlay, service, INSTAGRAM)
        expireSessionPause()
        assertExpiredPauseSurvivesNotices(harness.coordinator, harness.overlay, harness.events, harness.detector, service, INSTAGRAM)
    }

    @Test
    fun `expired session whole app pause ignores notices without changing or resetting it`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP), detection = surface())
        startOneMinuteSession(harness.coordinator, harness.overlay, service, YOUTUBE)
        expireSessionPause()
        assertExpiredPauseSurvivesNotices(harness.coordinator, harness.overlay, harness.events, harness.detector, service, YOUTUBE)
    }

    @Test
    fun `strict session expiry asks to keep holding for the whole pause`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP), strictness = Strictness.STRICT)
        startOneMinuteSession(harness.coordinator, harness.overlay, service, YOUTUBE)
        expireSessionPause()
        assertExpiredPause(harness.overlay, holdToContinue = true)
    }

    @Test
    fun `clock past session end shows the expired pause on the next notice without the timer`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        startOneMinuteSession(harness.coordinator, harness.overlay, service, YOUTUBE)
        harness.clock.instant = harness.clock.now().plusSeconds(61)
        foreground(harness.coordinator, service, YOUTUBE)
        assertExpiredPause(harness.overlay, holdToContinue = false)
    }

    @Test
    fun `scroll closure and daily limit override the expired session pause`() = runTest(dispatcher) {
        val scroll = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        startOneMinuteSession(scroll.coordinator, scroll.overlay, service, TIKTOK)
        expireSessionPause()
        assertThat(scroll.overlay.request!!.reason).isEqualTo(PauseReason.SESSION_EXPIRED)
        scroll.scrollStore.save(scroll.scrollStore.state.copy(closedUntil = scroll.clock.now().plusSeconds(3_600)))
        foreground(scroll.coordinator, service, TIKTOK)
        assertThat(scroll.overlay.isShowing).isTrue()
        assertThat(scroll.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)

        val limited = harness(app(OTRO_JUEGO, budget = 1, mode = BlockMode.WHOLE_APP))
        startOneMinuteSession(limited.coordinator, limited.overlay, service, OTRO_JUEGO)
        expireSessionPause()
        assertThat(limited.overlay.request!!.reason).isEqualTo(PauseReason.SESSION_EXPIRED)
        limited.metricsRepository.metrics = DailyMetrics(date = today, appUsage = listOf(AppUsage(OTRO_JUEGO, 60)))
        foreground(limited.coordinator, service, OTRO_JUEGO)
        assertThat(limited.overlay.isShowing).isTrue()
        assertThat(limited.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(limited.overlay.request!!.allowContinue).isFalse()
    }

    @Test
    fun `expired session pause keeps its countdown when it loses its window and returns`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        startOneMinuteSession(harness.coordinator, harness.overlay, service, YOUTUBE)
        expireSessionPause()
        val expired = harness.overlay.request!!
        val shown = harness.events.events.count { it.action == PauseAction.SHOWN }
        harness.overlay.lose()
        foreground(harness.coordinator, service, YOUTUBE)
        assertExpiredPauseUnchanged(harness.overlay, harness.events, expired, shown)
    }

    @Test
    fun `session expiry close goes home and clears the session`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()

        advanceTimeBy(60_001)
        runCurrent()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        assertThat(harness.home.calls).isEqualTo(1)
        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isFalse()
        assertThat(harness.events.events.last().action).isEqualTo(PauseAction.EXITED)
    }

    @Test
    fun `strict mode requires a long press before opening the session picker`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP), strictness = Strictness.STRICT)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        assertThat(harness.overlay.request!!.allowContinue).isTrue()
        assertThat(harness.overlay.request!!.holdToContinue).isTrue()

        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()

        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)
        assertThat(harness.events.events.map { it.action })
            .containsExactly(PauseAction.SHOWN, PauseAction.CONTINUED, PauseAction.SHOWN)
            .inOrder()
    }

    @Test
    fun `strict session survives subsequent foreground events`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP), strictness = Strictness.STRICT)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()
        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isTrue()

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isTrue()
        assertThat(harness.overlay.isShowing).isFalse()
    }

    @Test
    fun `budget exhausted while the picker is open blocks the session`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM, budget = 1), detection = surface())
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)

        harness.metricsRepository.metrics = DailyMetrics(
            date = today,
            appUsage = listOf(AppUsage(INSTAGRAM, 61)),
        )
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()

        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isFalse()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(harness.overlay.request!!.allowContinue).isFalse()
        assertThat(harness.events.events.none { it.action == PauseAction.SESSION_STARTED }).isTrue()
    }

    @Test
    fun `expiry in the background clears the session without a confirm over another app`() = runTest(dispatcher) {
        val harness = harness(
            app(YOUTUBE, mode = BlockMode.WHOLE_APP),
            second = app(INSTAGRAM, mode = BlockMode.WHOLE_APP),
        )
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()

        harness.clock.instant = harness.clock.now().plusSeconds(10)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.request!!.packageName).isEqualTo(INSTAGRAM)

        advanceTimeBy(60_001)
        runCurrent()

        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isFalse()
        assertThat(harness.overlay.request!!.packageName).isEqualTo(INSTAGRAM)
        assertThat(harness.overlay.request!!.reason).isNotEqualTo(PauseReason.SESSION_EXPIRED)
    }

    @Test
    fun `stop clears the active session`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()
        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isTrue()

        harness.coordinator.stop()

        assertThat(harness.coordinator.hasSessionForTesting(YOUTUBE)).isFalse()
    }

    @Test
    fun `screen off records cancelled`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))

        harness.coordinator.onScreenOff()
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.events.events.last().action).isEqualTo(PauseAction.CANCELLED)
    }

    @Test
    fun `volume panel noise never restarts the pause`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        val first = harness.overlay.request

        // The tracker now resolves the active app window, so volume keys only repeat
        // the same foreground app: the pause must stay as it is.
        repeat(5) {
            harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
            runCurrent()
        }

        assertThat(harness.overlay.request).isSameInstanceAs(first)
        assertThat(harness.overlay.hideCalls).isEqualTo(0)
        assertThat(harness.events.events.map { it.action }).containsExactly(PauseAction.SHOWN)
    }

    @Test
    fun `surface close goes back inside the app instead of home`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), detection = surface())
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.home.calls).isEqualTo(0)

        // The pause screen is gone and Instagram (still on Reels) is in front again.
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.home.backCalls).isEqualTo(1)
        assertThat(harness.overlay.isShowing).isFalse()

        // Back is performed once, not on every later event.
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.home.backCalls).isEqualTo(1)
        assertThat(harness.events.events.map { it.action })
            .containsExactly(PauseAction.SHOWN, PauseAction.EXITED)
            .inOrder()
    }

    @Test
    fun `a lost pause screen comes back without counting a new pause`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.overlay.lose()

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.PAUSE)
        assertThat(harness.events.events.map { it.action }).containsExactly(PauseAction.SHOWN)
    }

    @Test
    fun `answering the picker closes the pause screen`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        assertThat(harness.overlay.hideCalls).isEqualTo(0)

        harness.overlay.click(PauseAction.SESSION_STARTED, 3)
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.events.events.last().durationSec).isEqualTo(180)
    }
}

private suspend fun TestScope.startOneMinuteSession(
    coordinator: PauseCoordinator,
    overlay: FakeOverlayPresenter,
    service: AccessibilityService,
    packageName: String,
) {
    foreground(coordinator, service, packageName)
    overlay.click(PauseAction.CONTINUED)
    runCurrent()
    overlay.click(PauseAction.SESSION_STARTED, 1)
    runCurrent()
}

private suspend fun TestScope.foreground(coordinator: PauseCoordinator, service: AccessibilityService, packageName: String) {
    coordinator.onForeground(service, ForegroundApp(packageName, null))
    runCurrent()
}

private fun TestScope.expireSessionPause() {
    advanceTimeBy(60_001)
    runCurrent()
}

private suspend fun TestScope.assertExpiredPauseSurvivesNotices(
    coordinator: PauseCoordinator,
    overlay: FakeOverlayPresenter,
    events: FakePauseEventRepository,
    detector: FakeSurfaceDetector,
    service: AccessibilityService,
    packageName: String,
) {
    val expired = overlay.request!!
    val shown = events.events.count { it.action == PauseAction.SHOWN }
    detector.detection = surface(com.raul.lockin.core.model.rules.SurfaceType.SHORTS)
    foreground(coordinator, service, packageName)
    assertExpiredPauseUnchanged(overlay, events, expired, shown)

    detector.detection = null
    foreground(coordinator, service, packageName)
    foreground(coordinator, service, packageName)
    advanceTimeBy(1_600)
    runCurrent()
    assertExpiredPauseUnchanged(overlay, events, expired, shown)
}

private fun assertExpiredPauseUnchanged(
    overlay: FakeOverlayPresenter,
    events: FakePauseEventRepository,
    expired: OverlayRequest,
    shown: Int,
) {
    assertThat(overlay.isShowing).isTrue()
    assertThat(overlay.request).isSameInstanceAs(expired)
    assertThat(overlay.request!!.durationSec).isEqualTo(10)
    assertThat(overlay.request!!.reason).isEqualTo(PauseReason.SESSION_EXPIRED)
    assertThat(events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(shown)
}

private fun assertExpiredPause(overlay: FakeOverlayPresenter, holdToContinue: Boolean) {
    val request = overlay.request!!
    assertThat(overlay.isShowing).isTrue()
    assertThat(request.kind).isEqualTo(OverlayKind.PAUSE)
    assertThat(request.reason).isEqualTo(PauseReason.SESSION_EXPIRED)
    assertThat(request.durationSec).isEqualTo(10)
    assertThat(request.allowContinue).isTrue()
    assertThat(request.holdToContinue).isEqualTo(holdToContinue)
}

private const val YOUTUBE = "com.google.android.youtube"
private const val INSTAGRAM = "com.instagram.android"
private const val TIKTOK = "com.zhiliaoapp.musically"
private const val JUEGO = "com.example.juego"
private const val OTRO_JUEGO = "com.example.otroJuego"
private const val LAUNCHER = "com.example.launcher"
