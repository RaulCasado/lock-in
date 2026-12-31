package com.raul.lockin.core.domain.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.pause.PauseReason
import java.time.Instant
import org.junit.Test

class PauseOutcomesTest {

    private val start = Instant.parse("2026-12-11T12:00:00Z")

    @Test
    fun `close enter and leave are counted once per pause`() {
        val events = listOf(
            // Closed straight away.
            event(0, TIKTOK, PauseAction.SHOWN),
            event(20, TIKTOK, PauseAction.EXITED),
            // Continued: the picker logs a second SHOWN that is part of the same pause.
            event(600, JUEGO, PauseAction.SHOWN),
            event(620, JUEGO, PauseAction.CONTINUED),
            event(621, JUEGO, PauseAction.SHOWN),
            event(630, JUEGO, PauseAction.SESSION_STARTED),
            // Pressed Home during the pause.
            event(2_000, OTRO_JUEGO, PauseAction.SHOWN),
            event(2_005, OTRO_JUEGO, PauseAction.CANCELLED),
        )

        val summary = PauseOutcomes.summarize(events)

        assertThat(summary.total).isEqualTo(PauseOutcomeCounts(pauses = 3, closed = 1, entered = 1, left = 1, leftApp = 1))
        assertThat(summary.byPackage[JUEGO]!!.entered).isEqualTo(1)
    }

    @Test
    fun `not now in the picker counts as closed`() {
        val events = listOf(
            event(0, JUEGO, PauseAction.SHOWN),
            event(20, JUEGO, PauseAction.CONTINUED),
            event(21, JUEGO, PauseAction.SHOWN),
            event(25, JUEGO, PauseAction.EXITED),
        )

        assertThat(PauseOutcomes.summarize(events).total)
            .isEqualTo(PauseOutcomeCounts(pauses = 1, closed = 1, leftApp = 1))
    }

    @Test
    fun `a close followed by another pause of the same app within five minutes is a quick reopen`() {
        val events = listOf(
            event(0, TIKTOK, PauseAction.SHOWN),
            event(20, TIKTOK, PauseAction.EXITED),
            event(200, TIKTOK, PauseAction.SHOWN),
            event(220, TIKTOK, PauseAction.EXITED),
            // Ten minutes later: not a quick reopen.
            event(820, TIKTOK, PauseAction.SHOWN),
            event(840, TIKTOK, PauseAction.EXITED),
        )

        val total = PauseOutcomes.summarize(events).total

        assertThat(total.closed).isEqualTo(3)
        assertThat(total.leftApp).isEqualTo(3)
        assertThat(total.reopenedSoon).isEqualTo(1)
    }

    @Test
    fun `closing a reels pause keeps you in the app so the next one is not a reopen`() {
        val events = listOf(
            event(0, INSTAGRAM, PauseAction.SHOWN, PauseReason.SURFACE),
            event(5, INSTAGRAM, PauseAction.EXITED, PauseReason.SURFACE),
            event(60, INSTAGRAM, PauseAction.SHOWN, PauseReason.SURFACE),
            event(65, INSTAGRAM, PauseAction.EXITED, PauseReason.SURFACE),
        )

        val total = PauseOutcomes.summarize(events).total

        assertThat(total.closed).isEqualTo(2)
        assertThat(total.leftApp).isEqualTo(0)
        assertThat(total.reopenedSoon).isEqualTo(0)
    }

    @Test
    fun `budget blocks are not pauses and an unanswered pause still showing is not counted`() {
        val events = listOf(
            event(0, TIKTOK, PauseAction.SHOWN, PauseReason.BUDGET),
            event(5, TIKTOK, PauseAction.BLOCKED, PauseReason.BUDGET),
            event(60, JUEGO, PauseAction.SHOWN),
        )

        assertThat(PauseOutcomes.summarize(events).total).isEqualTo(PauseOutcomeCounts())
    }

    @Test
    fun `scroll closures are not pauses`() {
        val events = listOf(
            event(0, TIKTOK, PauseAction.SHOWN, PauseReason.SCROLL),
            event(5, TIKTOK, PauseAction.BLOCKED, PauseReason.SCROLL),
            event(10, TIKTOK, PauseAction.CANCELLED, PauseReason.SCROLL),
        )

        assertThat(PauseOutcomes.summarize(events).total).isEqualTo(PauseOutcomeCounts())
    }

    @Test
    fun `adding outcome counts sums every field`() {
        val first = PauseOutcomeCounts(pauses = 1, closed = 2, entered = 3, left = 4, leftApp = 5, reopenedSoon = 6)
        val second = PauseOutcomeCounts(pauses = 10, closed = 20, entered = 30, left = 40, leftApp = 50, reopenedSoon = 60)

        assertThat(first + second)
            .isEqualTo(PauseOutcomeCounts(pauses = 11, closed = 22, entered = 33, left = 44, leftApp = 55, reopenedSoon = 66))
    }

    @Test
    fun `a continued pause left in the picker counts as left`() {
        for (action in listOf(PauseAction.CONTINUED, PauseAction.SESSION_CONFIRMED)) {
            val events = listOf(
                event(0, JUEGO, PauseAction.SHOWN),
                event(20, JUEGO, action),
                event(40, JUEGO, PauseAction.CANCELLED),
            )

            assertThat(PauseOutcomes.summarize(events).total)
                .isEqualTo(PauseOutcomeCounts(pauses = 1, left = 1))
        }
    }

    @Test
    fun `reopening exactly five minutes after closing is still a quick reopen`() {
        val events = listOf(
            event(0, TIKTOK, PauseAction.SHOWN),
            event(20, TIKTOK, PauseAction.EXITED),
            event(320, TIKTOK, PauseAction.SHOWN),
            event(340, TIKTOK, PauseAction.EXITED),
        )

        assertThat(PauseOutcomes.summarize(events).total.reopenedSoon).isEqualTo(1)
    }

    @Test
    fun `events arrive in any order`() {
        val events = listOf(
            event(20, TIKTOK, PauseAction.EXITED),
            event(0, TIKTOK, PauseAction.SHOWN),
        )

        assertThat(PauseOutcomes.summarize(events).total.closed).isEqualTo(1)
    }

    private fun event(
        seconds: Long,
        packageName: String,
        action: PauseAction,
        reason: PauseReason = PauseReason.APP_OPEN,
    ) = PauseEvent(
        timestamp = start.plusSeconds(seconds),
        packageName = packageName,
        surface = null,
        reason = reason,
        action = action,
        durationSec = 0,
    )

    private companion object {
        const val TIKTOK = "com.zhiliaoapp.musically"
        const val JUEGO = "com.example.juego"
        const val OTRO_JUEGO = "com.example.otroJuego"
        const val INSTAGRAM = "com.instagram.android"
    }
}
