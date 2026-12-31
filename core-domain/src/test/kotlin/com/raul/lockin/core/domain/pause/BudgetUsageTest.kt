package com.raul.lockin.core.domain.pause

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import org.junit.Test

class BudgetUsageTest {

    private val now = Instant.parse("2026-11-14T22:00:00Z")
    private val dayStart = Instant.parse("2026-11-14T00:00:00Z")

    @Test
    fun `imported plus live since last import reconciles without double counting`() {
        val started = now.minusSeconds(1_800)
        val lastImport = now.minusSeconds(300)

        val used = BudgetUsage.reconciledSeconds(
            importedSeconds = 1_800,
            foregroundStartedAt = started,
            lastImport = lastImport,
            now = now,
            dayStart = dayStart,
        )

        assertThat(used).isEqualTo(2_100)
    }

    @Test
    fun `session started after last import adds the full live time`() {
        val started = now.minusSeconds(600)

        val used = BudgetUsage.reconciledSeconds(
            importedSeconds = 1_800,
            foregroundStartedAt = started,
            lastImport = now.minusSeconds(1_200),
            now = now,
            dayStart = dayStart,
        )

        assertThat(used).isEqualTo(2_400)
    }

    @Test
    fun `exact last import boundary adds the whole live session`() {
        val started = now.minusSeconds(600)

        val used = BudgetUsage.reconciledSeconds(
            importedSeconds = 100,
            foregroundStartedAt = started,
            lastImport = started,
            now = now,
            dayStart = dayStart,
        )

        assertThat(used).isEqualTo(700)
    }

    @Test
    fun `no foreground session returns imported only`() {
        assertThat(
            BudgetUsage.reconciledSeconds(900, null, now.minusSeconds(30), now, dayStart),
        ).isEqualTo(900)
    }

    @Test
    fun `no import cursor adds live to imported`() {
        assertThat(
            BudgetUsage.reconciledSeconds(60, now.minusSeconds(60), null, now, dayStart),
        ).isEqualTo(120)
    }

    @Test
    fun `a visit from yesterday at exact midnight adds no live seconds`() {
        val midnight = Instant.parse("2026-11-15T00:00:00Z")

        val used = BudgetUsage.reconciledSeconds(
            importedSeconds = 100,
            foregroundStartedAt = Instant.parse("2026-11-14T23:50:00Z"),
            lastImport = null,
            now = midnight,
            dayStart = midnight,
        )

        assertThat(used).isEqualTo(100)
    }

    @Test
    fun `a visit crossing midnight without a later import only adds the part since day start`() {
        val dayStartInMadrid = Instant.parse("2026-11-14T23:00:00Z")

        val used = BudgetUsage.reconciledSeconds(
            importedSeconds = 0,
            foregroundStartedAt = Instant.parse("2026-11-14T22:50:00Z"),
            lastImport = Instant.parse("2026-11-14T22:55:00Z"),
            now = Instant.parse("2026-11-14T23:05:00Z"),
            dayStart = dayStartInMadrid,
        )

        assertThat(used).isEqualTo(300)
    }

    @Test
    fun `a visit crossing midnight with a later import adds only the part after that import`() {
        val dayStartInMadrid = Instant.parse("2026-11-14T23:00:00Z")

        val used = BudgetUsage.reconciledSeconds(
            importedSeconds = 120,
            foregroundStartedAt = Instant.parse("2026-11-14T22:50:00Z"),
            lastImport = Instant.parse("2026-11-14T23:02:00Z"),
            now = Instant.parse("2026-11-14T23:05:00Z"),
            dayStart = dayStartInMadrid,
        )

        assertThat(used).isEqualTo(300)
    }
}
