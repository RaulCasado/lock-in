package com.raul.lockin.core.domain.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Instant
import java.time.LocalDate
import org.junit.Test

class PausePolicyTest {

    private val policy = PausePolicy()
    private val now = Instant.parse("2026-11-14T20:00:00Z")
    private val config = AppConfig(packageName = "com.example", label = "Example", enabled = true)

    @Test
    fun `normal request shows the configured pause`() {
        val decision = policy.decide(request(), lastClosedAt = null) as PauseDecision.Show
        assertThat(decision.durationSec).isEqualTo(10)
        assertThat(decision.allowContinue).isTrue()
        assertThat(decision.holdToContinue).isFalse()
        assertThat(decision.reason).isEqualTo(PauseReason.APP_OPEN)
    }

    @Test
    fun `the detected surface reaches the pause decision`() {
        val decision = policy.decide(request(surface = SurfaceType.REELS), lastClosedAt = null) as PauseDecision.Show

        assertThat(decision.surface).isEqualTo(SurfaceType.REELS)
    }

    @Test
    fun `cooldown suppresses a quick reopen`() {
        val decision = policy.decide(request(), lastClosedAt = now.minusSeconds(4))
        assertThat(decision).isInstanceOf(PauseDecision.Suppress::class.java)
    }

    @Test
    fun `cooldown expires after nine seconds`() {
        val decision = policy.decide(request(), lastClosedAt = now.minusSeconds(9))
        assertThat(decision).isInstanceOf(PauseDecision.Show::class.java)
    }

    @Test
    fun `screen off suppresses`() {
        val decision = policy.decide(request(screenInteractive = false), lastClosedAt = null)
        assertThat(decision).isInstanceOf(PauseDecision.Suppress::class.java)
    }

    @Test
    fun `strict mode keeps an exit behind a long press`() {
        val decision = policy.decide(request(strictness = Strictness.STRICT), null) as PauseDecision.Show
        assertThat(decision.allowContinue).isTrue()
        assertThat(decision.holdToContinue).isTrue()
    }

    @Test
    fun `zero budget blocks without continue`() {
        val decision = policy.decide(
            request(budget = BudgetState.BLOCKED, config = config.copy(dailyBudgetMinutes = 0)),
            null,
        ) as PauseDecision.Show
        assertThat(decision.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(decision.allowContinue).isFalse()
    }

    @Test
    fun `exhausted budget blocks without continue`() {
        val decision = policy.decide(
            request(budget = BudgetState.EXHAUSTED, config = config.copy(dailyBudgetMinutes = 10)),
            null,
        ) as PauseDecision.Show
        assertThat(decision.reason).isEqualTo(PauseReason.BUDGET)
        assertThat(decision.allowContinue).isFalse()
    }

    @Test
    fun `disabled app suppresses`() {
        val decision = policy.decide(request(config = config.copy(enabled = false)), null)
        assertThat(decision).isInstanceOf(PauseDecision.Suppress::class.java)
    }

    @Test
    fun `budget tracker handles boundaries and midnight`() {
        val tracker = BudgetTracker()
        val date = LocalDate.of(2026, 11, 14)
        val limited = config.copy(dailyBudgetMinutes = 10)

        assertThat(tracker.evaluate(limited, 0, date, date)).isEqualTo(BudgetState.AVAILABLE)
        assertThat(tracker.evaluate(limited, 599, date, date)).isEqualTo(BudgetState.AVAILABLE)
        assertThat(tracker.evaluate(limited, 600, date, date)).isEqualTo(BudgetState.EXHAUSTED)
        assertThat(tracker.evaluate(limited, 0, date.minusDays(1), date)).isEqualTo(BudgetState.AVAILABLE)
        assertThat(tracker.evaluate(config.copy(dailyBudgetMinutes = 0), 0, date, date))
            .isEqualTo(BudgetState.BLOCKED)
        assertThat(tracker.evaluate(config.copy(dailyBudgetMinutes = null), 99_999, date, date))
            .isEqualTo(BudgetState.UNLIMITED)
    }

    private fun request(
        screenInteractive: Boolean = true,
        strictness: Strictness = Strictness.BALANCED,
        budget: BudgetState = BudgetState.AVAILABLE,
        config: AppConfig = this.config,
        surface: SurfaceType? = null,
    ) = PauseRequest(
        packageName = "com.example",
        surface = surface,
        reason = PauseReason.APP_OPEN,
        now = now,
        screenInteractive = screenInteractive,
        budget = budget,
        strictness = strictness,
        config = config,
    )
}
