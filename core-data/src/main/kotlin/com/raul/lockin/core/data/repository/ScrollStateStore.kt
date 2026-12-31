package com.raul.lockin.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.NightRecord
import com.raul.lockin.core.domain.mode.pruned
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.domain.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Named
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

interface ScrollStateStore {
    suspend fun read(): ScrollState
    suspend fun save(state: ScrollState)
}

interface ModeStateStore {
    val mode: Flow<ModeState>
    suspend fun readMode(): ModeState
    suspend fun updateMode(transform: (ModeState) -> ModeState)
}

class ScrollStateDataStore @Inject constructor(
    @param:Named("scroll_state") private val store: DataStore<Preferences>,
    private val clock: Clock,
) : ScrollStateStore,
    ModeStateStore {
    override suspend fun read(): ScrollState {
        val p = store.data.first()
        val day = p[DAY]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return ScrollState()
        return ScrollState(day, p[SHIFTS] ?: 0, Duration.ofNanos(p[SPENT] ?: 0L), p[CLOSED_UNTIL]?.let(Instant::ofEpochMilli))
    }

    override suspend fun save(state: ScrollState) {
        store.edit { p ->
            state.day?.let { p[DAY] = it.toString() } ?: p.remove(DAY)
            p[SHIFTS] = state.shifts
            p[SPENT] = state.spent.toNanos()
            state.closedUntil?.let { p[CLOSED_UNTIL] = it.toEpochMilli() } ?: p.remove(CLOSED_UNTIL)
        }
    }

    override val mode: Flow<ModeState> = store.data.map(::decodeMode).distinctUntilChanged()
    override suspend fun readMode(): ModeState = decodeMode(store.data.first())

    override suspend fun updateMode(transform: (ModeState) -> ModeState) {
        store.edit { it[MODE_KEY] = encodeMode(transform(decodeMode(it))) }
    }

    private fun encodeMode(state: ModeState): String {
        val clean = state.pruned(clock.now(), clock.zoneId())
        val nights = clean.nights.joinToString(";") {
            listOf(it.date, it.asleepAt?.toEpochMilli() ?: "-", it.wokeAt?.toEpochMilli() ?: "-").joinToString("|")
        }
        return listOf(
            clean.phase?.name ?: "-",
            clean.startedAt?.toEpochMilli() ?: "-",
            clean.endsAt?.toEpochMilli() ?: "-",
            clean.questionDismissedAt?.toEpochMilli() ?: "-",
            nights,
        ).joinToString("|")
    }

    private fun decodeMode(p: Preferences): ModeState {
        val parts = p[MODE_KEY]?.split("|", limit = 5)?.takeIf { it.size == 5 } ?: return ModeState()
        return runCatching {
            ModeState(
                phase = parts[0].takeIf { it != "-" }?.let(ModePhase::valueOf),
                startedAt = epoch(parts[1]),
                endsAt = epoch(parts[2]),
                questionDismissedAt = epoch(parts[3]),
                nights = parts[4].takeIf { it.isNotEmpty() }?.split(';')?.mapNotNull(::modeNight).orEmpty(),
            ).pruned(clock.now(), clock.zoneId())
        }.getOrNull() ?: ModeState()
    }
}

private fun epoch(raw: String): Instant? = raw.takeIf { it != "-" }?.toLongOrNull()?.let(Instant::ofEpochMilli)

private fun modeNight(raw: String): NightRecord? = runCatching {
    val p = raw.split("|")
    NightRecord(LocalDate.parse(p[0]), epoch(p[1]), epoch(p[2]))
}.getOrNull()

private val MODE_KEY = stringPreferencesKey("mode")
private val DAY = stringPreferencesKey("day")
private val SHIFTS = intPreferencesKey("shifts")
private val SPENT = longPreferencesKey("spent_nanos")
private val CLOSED_UNTIL = longPreferencesKey("closed_until")
