package com.raul.lockin.core.domain.usage

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType as Type
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Test

class UsageSessionizerTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val date = LocalDate.of(2026, 11, 14)
    private val sessionizer = UsageSessionizer()

    @Test
    fun `single app session is closed by pause`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 30),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().packageName).isEqualTo("com.example")
        assertThat(result.sessions.single().duration.seconds).isEqualTo(1_800)
    }

    @Test
    fun `two activities of the same package do not duplicate time`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 2),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 3),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 5),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(300)
    }

    @Test
    fun `pausing a background activity keeps the foreground session`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example.other", Type.ACTIVITY_RESUMED, 10, 1),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2),
            event("com.example.other", Type.ACTIVITY_PAUSED, 10, 5),
        )

        assertThat(result.sessions.map { it.packageName })
            .containsExactly("com.example", "com.example.other")
            .inOrder()
        assertThat(result.sessions[0].duration.seconds).isEqualTo(60)
        assertThat(result.sessions[1].duration.seconds).isEqualTo(240)
    }

    @Test
    fun `late stop of the previous screen does not end the app session`() {
        // Opening a detail screen pauses the feed, resumes the detail and only then stops the feed.
        val app = "com.example"
        val result = sessionize(
            UsageEvent(app, Type.ACTIVITY_RESUMED, at(10, 0, 0), "FeedActivity"),
            UsageEvent(app, Type.ACTIVITY_PAUSED, at(10, 5, 0), "FeedActivity"),
            UsageEvent(app, Type.ACTIVITY_RESUMED, at(10, 5, 0).plusMillis(300), "DetailActivity"),
            UsageEvent(app, Type.ACTIVITY_STOPPED, at(10, 5, 1), "FeedActivity"),
            UsageEvent(app, Type.ACTIVITY_PAUSED, at(10, 6, 30), "DetailActivity"),
            UsageEvent(app, Type.ACTIVITY_STOPPED, at(10, 6, 31), "DetailActivity"),
        )

        // Feed 10:00:00 -> 10:05:00 = 300 s, Detail 10:05:00.3 -> 10:06:30 = 89 s (whole seconds).
        // Ending the session at the late stop would cut the second activity short.
        assertThat(result.sessions.filter { it.packageName == app }.map { it.duration.seconds })
            .containsExactly(300L, 89L)
            .inOrder()
    }

    @Test
    fun `an app stays open while any of its screens remains open`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "FeedActivity"),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 1, className = "DetailActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2, className = "FeedActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 5, className = "DetailActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(300)
    }

    @Test
    fun `stop closes the screen when its pause is missing`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 2, className = "HomeActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(120)
    }

    @Test
    fun `paused without an open screen still records its pending stop`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_PAUSED, 10, 0, className = "ProfileActivity"),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 1, className = "ProfileActivity"),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 2, className = "ProfileActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 4, className = "ProfileActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(180)
    }

    @Test
    fun `late stop after reopening the same screen class does not close the new screen`() {
        val profile = "ProfileActivity"
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = profile),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 1, className = profile),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 2, className = profile),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 3, className = profile),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 4, className = profile),
        )

        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(60L, 120L).inOrder()
    }

    @Test
    fun `repeated resume of the same screen does not duplicate it`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 1, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2, className = "HomeActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(120)
        assertThat(result.sessions.single().isLive).isFalse()
    }

    @Test
    fun `two apps with several screens share focus without overlapping sessions`() {
        val result = sessionize(
            event("com.a", Type.ACTIVITY_RESUMED, 10, 0, className = "A1"),
            event("com.a", Type.ACTIVITY_RESUMED, 10, 1, className = "A2"),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 2, className = "B1"),
            event("com.a", Type.ACTIVITY_PAUSED, 10, 3, className = "A2"),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 4, className = "B2"),
            event("com.b", Type.ACTIVITY_PAUSED, 10, 5, className = "B1"),
            event("com.b", Type.ACTIVITY_PAUSED, 10, 6, className = "B2"),
            event("com.a", Type.ACTIVITY_PAUSED, 10, 7, className = "A1"),
        )

        assertThat(result.sessions.map { it.packageName })
            .containsExactly("com.a", "com.b", "com.a")
            .inOrder()
        assertThat(result.sessions.map { it.duration.seconds })
            .containsExactly(120L, 240L, 60L)
            .inOrder()
    }

    @Test
    fun `paused without class closes the last screen of the package`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "ScreenA"),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 1, className = "ScreenB"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 3, className = "ScreenA"),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 4, className = "ScreenB"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(180)
    }

    @Test
    fun `paused class without a matching screen falls back to the screen without class`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 1, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2, className = "OtherActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 3, className = "HomeActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(180)
    }

    @Test
    fun `paused class that matches nothing and has no classless screen does nothing`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 1, className = "OtherActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2, className = "HomeActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(120)
    }

    @Test
    fun `a classless pause remembers its pending stop after reopening the same screen`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 1),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 2, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 3, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 4, className = "HomeActivity"),
        )

        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(60L, 120L).inOrder()
    }

    @Test
    fun `a second pending pause keeps the new screen open until both stops are consumed`() {
        val profile = "ProfileActivity"
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = profile),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 1, className = profile),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 2, className = profile),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 3, className = profile),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 4, className = profile),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 5, className = profile),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 6, className = profile),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 7, className = profile),
        )

        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(60L, 60L, 180L).inOrder()
    }

    @Test
    fun `screen off clears the active order so no old app returns as a ghost session`() {
        val result = sessionize(
            event("com.a", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 1),
            event("android", Type.SCREEN_NON_INTERACTIVE, 10, 2),
            event("android", Type.SCREEN_INTERACTIVE, 10, 3),
            event("com.a", Type.ACTIVITY_RESUMED, 10, 4),
            event("com.a", Type.ACTIVITY_PAUSED, 10, 5),
        )

        assertThat(result.sessions.map { it.packageName }).containsExactly("com.a", "com.b", "com.a").inOrder()
        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(60L, 60L, 60L).inOrder()
    }

    @Test
    fun `screen off clears open screens so a reopened app closes normally`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("android", Type.SCREEN_NON_INTERACTIVE, 10, 1),
            event("android", Type.SCREEN_INTERACTIVE, 10, 2),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 3, className = "DetailActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 4, className = "DetailActivity"),
        )

        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(60L, 60L).inOrder()
    }

    @Test
    fun `keyguard hidden without an interactive screen or keyguard is not an unlock`() {
        val result = sessionize(event("android", Type.KEYGUARD_HIDDEN, 10, 0))

        assertThat(result.unlockTimestamps).isEmpty()
    }

    @Test
    fun `unlocks exactly one second apart count as two`() {
        val result = sessionize(
            event("android", Type.SCREEN_INTERACTIVE, 7, 0),
            event("android", Type.KEYGUARD_SHOWN, 7, 59, 59),
            event("android", Type.KEYGUARD_HIDDEN, 8, 0, 0),
            event("android", Type.KEYGUARD_SHOWN, 8, 0, 0, millis = 500),
            event("android", Type.KEYGUARD_HIDDEN, 8, 0, 1),
        )

        assertThat(result.unlockTimestamps).hasSize(2)
    }

    @Test
    fun `device shutdown closes a visible keyguard`() {
        val result = sessionize(
            event("android", Type.KEYGUARD_SHOWN, 10, 0),
            event("android", Type.DEVICE_SHUTDOWN, 10, 5),
        )

        assertThat(result.keyguardIntervals).hasSize(1)
        assertThat(result.keyguardIntervals.single().duration.seconds).isEqualTo(300)
    }

    @Test
    fun `same timestamp events follow the declared priority`() {
        val at10 = at(10, 0)
        val result = sessionizer.sessionize(
            events = listOf(
                UsageEvent("android", Type.DEVICE_SHUTDOWN, at10),
                UsageEvent("android", Type.SCREEN_INTERACTIVE, at10),
                UsageEvent("com.example", Type.ACTIVITY_RESUMED, at10),
            ),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = at(11, 0),
        )

        assertThat(result.sessions).isEmpty()
        assertThat(result.screenIntervals).isEmpty()
    }

    @Test
    fun `stopped without class is ignored`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 1),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 2, className = "HomeActivity"),
        )

        assertThat(result.sessions).hasSize(1)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(120)
    }

    @Test
    fun `screen off closes all sessions`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.SCREEN_NON_INTERACTIVE, 10, 15),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 20),
        )

        assertThat(result.sessions.single().duration.seconds).isEqualTo(900)
    }

    @Test
    fun `keyguard shown closes all sessions`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.KEYGUARD_SHOWN, 10, 10),
        )

        assertThat(result.sessions.single().duration.seconds).isEqualTo(600)
        assertThat(result.keyguardIntervals).hasSize(1)
    }

    @Test
    fun `device shutdown closes all sessions`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.DEVICE_SHUTDOWN, 10, 5),
        )

        assertThat(result.sessions.single().duration.seconds).isEqualTo(300)
    }

    @Test
    fun `open session is clipped at now and marked live`() {
        val now = at(10, 40)
        val result = sessionizer.sessionize(
            events = listOf(event("com.example", Type.ACTIVITY_RESUMED, 10, 0)),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = now,
        )

        assertThat(result.sessions.single().isLive).isTrue()
        assertThat(result.sessions.single().end).isEqualTo(now)
        assertThat(result.sessions.single().duration.seconds).isEqualTo(2_400)
    }

    @Test
    fun `duplicate events are replayed once`() {
        val resumed = event("com.example", Type.ACTIVITY_RESUMED, 10, 0)
        val result = sessionize(
            resumed,
            resumed,
            event("com.example", Type.ACTIVITY_PAUSED, 10, 10),
        )

        assertThat(result.sessions.single().duration.seconds).isEqualTo(600)
    }

    @Test
    fun `out of order events are sorted before replaying`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_PAUSED, 10, 10),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
        )

        assertThat(result.sessions.single().duration.seconds).isEqualTo(600)
    }

    @Test
    fun `second package takes focus and first session ends`() {
        val result = sessionize(
            event("com.a", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 10),
            event("com.a", Type.ACTIVITY_PAUSED, 10, 15),
            event("com.b", Type.ACTIVITY_PAUSED, 10, 20),
        )

        assertThat(result.sessions.map { it.packageName }).containsExactly("com.a", "com.b").inOrder()
        assertThat(result.sessions[0].duration.seconds).isEqualTo(600)
        assertThat(result.sessions[1].duration.seconds).isEqualTo(600)
    }

    @Test
    fun `focus returns to the previous active package when the current one pauses`() {
        val result = sessionize(
            event("com.a", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.b", Type.ACTIVITY_RESUMED, 10, 10),
            event("com.b", Type.ACTIVITY_PAUSED, 10, 20),
            event("com.a", Type.ACTIVITY_PAUSED, 10, 30),
        )

        assertThat(result.sessions.map { it.packageName }).containsExactly("com.a", "com.b", "com.a").inOrder()
        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(600L, 600L, 600L).inOrder()
    }

    @Test
    fun `ignored packages never create app sessions`() {
        val result = sessionizer.sessionize(
            events = listOf(
                event("com.raul.lockin", Type.ACTIVITY_RESUMED, 10, 0),
                event("com.raul.lockin", Type.ACTIVITY_PAUSED, 10, 10),
            ),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = at(23, 59),
            ignoredPackages = setOf("com.raul.lockin"),
        )

        assertThat(result.sessions).isEmpty()
    }

    @Test
    fun `screen intervals are closed by screen off`() {
        val result = sessionize(
            event("android", Type.SCREEN_INTERACTIVE, 8, 0),
            event("android", Type.SCREEN_NON_INTERACTIVE, 9, 0),
        )

        assertThat(result.screenIntervals).hasSize(1)
        assertThat(result.screenIntervals.single().duration.seconds).isEqualTo(3_600)
    }

    @Test
    fun `unlocks are deduplicated within one second`() {
        val result = sessionize(
            event("android", Type.SCREEN_INTERACTIVE, 7, 0),
            event("android", Type.KEYGUARD_SHOWN, 8, 0),
            event("android", Type.KEYGUARD_HIDDEN, 8, 0, millis = 100),
            event("android", Type.KEYGUARD_SHOWN, 8, 0, millis = 500),
            event("android", Type.KEYGUARD_HIDDEN, 8, 0, millis = 700),
            event("android", Type.KEYGUARD_SHOWN, 8, 1),
            event("android", Type.KEYGUARD_HIDDEN, 8, 2),
        )

        assertThat(result.unlockTimestamps).hasSize(2)
    }

    @Test
    fun `hidden without shown counts when the screen was interactive`() {
        val result = sessionize(
            event("android", Type.SCREEN_INTERACTIVE, 7, 0),
            event("android", Type.KEYGUARD_HIDDEN, 8, 0),
        )

        assertThat(result.unlockTimestamps).hasSize(1)
    }

    @Test
    fun `locked screen off and on re-enters keyguard without another keyguard event`() {
        val result = sessionize(
            event("android", Type.KEYGUARD_SHOWN, 10, 0),
            event("android", Type.SCREEN_NON_INTERACTIVE, 10, 5),
            event("android", Type.SCREEN_INTERACTIVE, 10, 10),
            event("android", Type.SCREEN_NON_INTERACTIVE, 10, 15),
            event("android", Type.SCREEN_INTERACTIVE, 10, 20),
            event("android", Type.SCREEN_NON_INTERACTIVE, 10, 25),
        )

        assertThat(result.keyguardIntervals).hasSize(3)
        assertThat(result.keyguardIntervals.map { it.duration.seconds })
            .containsExactly(300L, 300L, 300L)
            .inOrder()
        assertThat(result.unlockTimestamps).isEmpty()
    }

    @Test
    fun `screen off clears pending pause bookkeeping`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 1, className = "HomeActivity"),
            event("android", Type.SCREEN_NON_INTERACTIVE, 10, 2),
            event("android", Type.SCREEN_INTERACTIVE, 10, 3),
            event("com.example", Type.ACTIVITY_RESUMED, 10, 4, className = "HomeActivity"),
            event("com.example", Type.ACTIVITY_STOPPED, 10, 5, className = "HomeActivity"),
        )

        assertThat(result.sessions.map { it.duration.seconds }).containsExactly(60L, 60L).inOrder()
        assertThat(result.sessions.none { it.isLive }).isTrue()
    }

    @Test
    fun `coverage uses the first and last relevant events`() {
        val result = sessionize(
            event("com.example", Type.ACTIVITY_RESUMED, 10, 0),
            event("com.example", Type.ACTIVITY_PAUSED, 10, 30),
        )

        assertThat(result.coverage.start).isEqualTo(at(10, 0))
        assertThat(result.coverage.end).isEqualTo(at(10, 30))
        assertThat(result.coverage.hasData).isTrue()
    }

    @Test
    fun `events outside the window are ignored`() {
        val result = sessionizer.sessionize(
            events = listOf(
                event("com.example", Type.ACTIVITY_RESUMED, 9, 0),
                event("com.example", Type.ACTIVITY_PAUSED, 9, 30),
            ),
            windowStart = at(10, 0),
            windowEnd = at(12, 0),
            now = at(12, 0),
        )

        assertThat(result.sessions).isEmpty()
        assertThat(result.coverage.hasData).isFalse()
    }

    @Test
    fun `initially interactive screen creates an interval from window start`() {
        val result = sessionizer.sessionize(
            events = listOf(event("android", Type.SCREEN_NON_INTERACTIVE, 1, 0)),
            windowStart = at(0, 0),
            windowEnd = at(2, 0),
            now = at(2, 0),
            initiallyInteractive = true,
        )

        assertThat(result.screenIntervals.single().duration.seconds).isEqualTo(3_600)
    }

    @Test
    fun `open screen interval extends coverage to the observation end`() {
        val now = at(20, 0)
        val result = sessionizer.sessionize(
            events = listOf(event("android", Type.SCREEN_INTERACTIVE, 10, 0)),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = now,
        )

        assertThat(result.coverage.hasData).isTrue()
        assertThat(result.coverage.start).isEqualTo(at(10, 0))
        assertThat(result.coverage.end).isEqualTo(now)
        assertThat(result.screenIntervals.single().duration.seconds).isEqualTo(36_000)
    }

    @Test
    fun `open app session extends coverage to the observation end`() {
        val now = at(20, 0)
        val result = sessionizer.sessionize(
            events = listOf(
                event("android", Type.SCREEN_INTERACTIVE, 10, 0),
                event("com.example", Type.ACTIVITY_RESUMED, 10, 5),
            ),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = now,
        )

        assertThat(result.coverage.end).isEqualTo(now)
        assertThat(result.sessions.single().isLive).isTrue()
    }

    @Test
    fun `closed day coverage ends at the last real event, not now`() {
        val result = sessionizer.sessionize(
            events = listOf(
                event("android", Type.SCREEN_INTERACTIVE, 10, 0),
                event("android", Type.SCREEN_NON_INTERACTIVE, 11, 0),
            ),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = at(20, 0),
        )

        assertThat(result.coverage.end).isEqualTo(at(11, 0))
        assertThat(result.coverage.end).isNotEqualTo(at(20, 0))
    }

    @Test
    fun `initially interactive with no events creates an observed interval`() {
        val result = sessionizer.sessionize(
            events = emptyList(),
            windowStart = at(0, 0),
            windowEnd = at(23, 59),
            now = at(20, 0),
            initiallyInteractive = true,
        )

        assertThat(result.coverage.hasData).isTrue()
        assertThat(result.coverage.end).isEqualTo(at(20, 0))
        assertThat(result.screenIntervals.single().duration.seconds).isEqualTo(72_000)
    }

    @Test
    fun `random event sequences keep sessions ordered inside the window`() {
        val packages = listOf("com.example.one", "com.example.two", "com.example.three")
        val screens = listOf("HomeActivity", "DetailActivity", "SettingsActivity", null)
        val activityTypes = setOf(Type.ACTIVITY_RESUMED, Type.ACTIVITY_PAUSED, Type.ACTIVITY_STOPPED)
        val windowStart = at(0, 0)
        val windowEnd = at(23, 59, 59)

        repeat(40) { seed ->
            val random = Random(seed)
            fun nextEvent(): UsageEvent {
                val type = when (random.nextInt(100)) {
                    in 0..42 -> Type.ACTIVITY_RESUMED
                    in 43..62 -> Type.ACTIVITY_PAUSED
                    in 63..72 -> Type.ACTIVITY_STOPPED
                    in 73..79 -> Type.KEYGUARD_SHOWN
                    in 80..86 -> Type.KEYGUARD_HIDDEN
                    in 87..92 -> Type.SCREEN_NON_INTERACTIVE
                    else -> Type.SCREEN_INTERACTIVE
                }
                val timestamp = windowStart.plusMillis(random.nextLong(0L, 86_399_000L))
                if (type in activityTypes) {
                    val packageName = packages[random.nextInt(packages.size)]
                    val className = screens[random.nextInt(screens.size)]
                    return UsageEvent(packageName, type, timestamp, className)
                }
                return UsageEvent("android", type, timestamp)
            }

            val events = mutableListOf<UsageEvent>()
            repeat(160) {
                val event = nextEvent()
                events += event
                if (random.nextInt(12) == 0) events += event
            }
            val result = sessionizer.sessionize(
                events = events,
                windowStart = windowStart,
                windowEnd = windowEnd,
                now = windowEnd,
            )

            assertWithMessage("seed $seed: start < end")
                .that(result.sessions.all { it.start.isBefore(it.end) })
                .isTrue()
            assertWithMessage("seed $seed: session outside window")
                .that(result.sessions.all { !it.start.isBefore(windowStart) && !it.end.isAfter(windowEnd) })
                .isTrue()
            val ordered = result.sessions.sortedBy { it.start }
            assertWithMessage("seed $seed: overlapping sessions")
                .that(ordered.zipWithNext().all { (first, second) -> !second.start.isBefore(first.end) })
                .isTrue()
        }
    }

    @Test
    fun `empty input produces empty result`() {
        val result = sessionizer.sessionize(emptyList(), at(0, 0), at(23, 59), at(23, 59))

        assertThat(result.sessions).isEmpty()
        assertThat(result.screenIntervals).isEmpty()
        assertThat(result.unlockTimestamps).isEmpty()
        assertThat(result.coverage.hasData).isFalse()
    }

    private fun event(
        packageName: String,
        type: Type,
        hour: Int,
        minute: Int,
        second: Int = 0,
        millis: Long = 0,
        className: String? = null,
    ): UsageEvent = UsageEvent(packageName, type, at(hour, minute, second).plusMillis(millis), className)

    private fun sessionize(vararg events: UsageEvent): SessionizationResult = sessionizer.sessionize(
        events = events.toList(),
        windowStart = at(0, 0),
        windowEnd = at(23, 59, 59),
        now = at(23, 59, 59),
    )

    private fun at(hour: Int, minute: Int, second: Int = 0): Instant =
        date.atTime(LocalTime.of(hour, minute, second)).atZone(zone).toInstant()
}
