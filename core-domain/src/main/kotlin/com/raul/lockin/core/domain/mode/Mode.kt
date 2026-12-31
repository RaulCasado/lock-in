package com.raul.lockin.core.domain.mode

import com.raul.lockin.core.domain.scroll.ScrollApps
import com.raul.lockin.core.domain.scroll.isScrollSurface
import com.raul.lockin.core.model.config.IgnoredPackages
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ModePhase { BEFORE_SLEEP, SLEEPING, FIRST_HOUR, FOCUS }
data class NightRecord(
    val date: LocalDate,
    val asleepAt: Instant? = null,
    val wokeAt: Instant? = null,
)
data class ModeState(
    val phase: ModePhase? = null,
    val startedAt: Instant? = null,
    val endsAt: Instant? = null,
    val questionDismissedAt: Instant? = null,
    val nights: List<NightRecord> = emptyList(),
)
data class ActiveMode(
    val phase: ModePhase,
    val startedAt: Instant,
    val endsAt: Instant?,
)

private val SHORTEST_NIGHT: Duration = Duration.ofHours(3)
private val SNOOZE: Duration = Duration.ofMinutes(30)
private val NIGHT_LIMIT: Duration = Duration.ofHours(16)
private const val NIGHTS_KEPT_DAYS = 60L

fun ModeState.shouldSilence(now: Instant): Boolean = active(now)?.phase.let { it == ModePhase.SLEEPING || it == ModePhase.FOCUS }

fun ModeState.nextChange(now: Instant): Instant? = active(now)?.let { current ->
    if (current.phase == ModePhase.SLEEPING) current.startedAt.plus(NIGHT_LIMIT) else current.endsAt
}

fun ModeState.active(now: Instant): ActiveMode? {
    val start = startedAt ?: return null
    return when (phase) {
        null -> null
        ModePhase.BEFORE_SLEEP -> endsAt?.let { if (now.isBefore(it)) ActiveMode(ModePhase.BEFORE_SLEEP, start, it) else sleeping(it, now) }
        ModePhase.SLEEPING -> sleeping(start, now)
        ModePhase.FIRST_HOUR -> endsAt?.takeIf { now.isBefore(it) }?.let { ActiveMode(ModePhase.FIRST_HOUR, start, it) }
        ModePhase.FOCUS -> if (endsAt == null || now.isBefore(endsAt)) ActiveMode(ModePhase.FOCUS, start, endsAt) else null
    }
}

fun ModeState.questionDue(now: Instant): Boolean {
    val current = active(now) ?: return false
    if (current.phase != ModePhase.SLEEPING || now.isBefore(current.startedAt.plus(SHORTEST_NIGHT))) return false
    return questionDismissedAt?.let { !now.isBefore(it.plus(SNOOZE)) } ?: true
}

fun ModeState.startBeforeSleep(now: Instant, minutes: Int): ModeState {
    require(minutes >= 0) { "minutes must be >= 0" }
    val base = copy(phase = null, startedAt = null, endsAt = null, questionDismissedAt = null)
    return if (minutes == 0) {
        base.copy(phase = ModePhase.SLEEPING, startedAt = now)
    } else {
        base.copy(phase = ModePhase.BEFORE_SLEEP, startedAt = now, endsAt = now.plus(Duration.ofMinutes(minutes.toLong())))
    }
}

fun ModeState.startFocus(now: Instant, minutes: Int): ModeState {
    require(minutes >= 0) { "minutes must be >= 0" }
    val end = minutes.takeIf { it > 0 }?.let { now.plus(Duration.ofMinutes(it.toLong())) }
    return copy(phase = ModePhase.FOCUS, startedAt = now, endsAt = end, questionDismissedAt = null)
}

fun ModeState.sleepNow(now: Instant): ModeState =
    copy(phase = ModePhase.SLEEPING, startedAt = now, endsAt = null, questionDismissedAt = null)
fun ModeState.dismissQuestion(now: Instant): ModeState = copy(questionDismissedAt = now)

fun ModeState.wake(now: Instant, zone: ZoneId, firstHourMinutes: Int): ModeState {
    val current = active(now)?.takeIf { it.phase == ModePhase.SLEEPING } ?: return this
    val today = now.atZone(zone).toLocalDate()
    val asleep = Duration.between(current.startedAt, now)
    val known = nights.firstOrNull { it.date == today }?.length() ?: Duration.ZERO
    val counts = asleep >= SHORTEST_NIGHT && asleep > known
    return copy(
        phase = ModePhase.FIRST_HOUR,
        startedAt = now,
        endsAt = now.plus(Duration.ofMinutes(firstHourMinutes.toLong())),
        questionDismissedAt = null,
        nights = if (counts) nights.filterNot { it.date == today } + NightRecord(today, current.startedAt, now) else nights,
    ).pruned(now, zone)
}

fun ModeState.stopEarly(now: Instant, zone: ZoneId): ModeState =
    copy(phase = null, startedAt = null, endsAt = null, questionDismissedAt = null).pruned(now, zone)

fun ModeState.pruned(now: Instant, zone: ZoneId): ModeState {
    val cutoff = now.atZone(zone).toLocalDate().minusDays(NIGHTS_KEPT_DAYS)
    return copy(nights = nights.filter { it.date.isAfter(cutoff) })
}

private fun NightRecord.length(): Duration? = asleepAt?.let { start -> wokeAt?.let { Duration.between(start, it) } }

private fun sleeping(start: Instant, now: Instant): ActiveMode? =
    if (now.isBefore(start.plus(NIGHT_LIMIT))) ActiveMode(ModePhase.SLEEPING, start, null) else null

private val phonePackages = setOf(
    "com.android.dialer",
    "com.google.android.dialer",
    "com.android.incallui",
    "com.android.telecom",
    "com.android.server.telecom",
)

fun closedByMode(packageName: String, surface: SurfaceType?, leisurePackages: Set<String>): Boolean =
    packageName !in IgnoredPackages.defaults && packageName !in phonePackages && (
        packageName in leisurePackages || ScrollApps.isWhole(packageName) ||
            (ScrollApps.isPartial(packageName) && surface.isScrollSurface())
        )
