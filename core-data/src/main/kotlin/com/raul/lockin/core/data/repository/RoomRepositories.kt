package com.raul.lockin.core.data.repository

import com.raul.lockin.core.data.db.dao.CheckInDao
import com.raul.lockin.core.data.db.dao.DailyMetricsDao
import com.raul.lockin.core.data.mapper.toEntity
import com.raul.lockin.core.data.mapper.toModel
import com.raul.lockin.core.domain.checkin.CheckInValidation
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.metrics.DailyMetrics
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@Singleton
class RoomMetricsRepository @Inject constructor(private val dailyMetricsDao: DailyMetricsDao) : MetricsRepository {

    override fun observeDay(date: LocalDate): Flow<DailyMetrics?> = dailyMetricsDao.observe(date.toString()).map { it?.toModel() }

    override fun observeRange(start: LocalDate, end: LocalDate): Flow<List<DailyMetrics>> {
        if (end.isBefore(start)) return flowOf(emptyList())
        return dailyMetricsDao.observeRange(start.toString(), end.toString()).map { list -> list.map { it.toModel() } }
    }

    override fun observeFirstObservedBefore(date: LocalDate, limit: Int): Flow<List<DailyMetrics>> =
        dailyMetricsDao.observeFirstObservedBefore(date.toString(), limit).map { list -> list.map { it.toModel() } }

    override suspend fun getDay(date: LocalDate): DailyMetrics? = dailyMetricsDao.get(date.toString())?.toModel()
}

@Singleton
class RoomCheckInRepository @Inject constructor(
    private val checkInDao: CheckInDao,
    private val validator: CheckInValidator,
    private val clock: Clock,
) : CheckInRepository {

    override fun observe(date: LocalDate): Flow<CheckIn?> = checkInDao.observe(date.toString()).map { it?.toModel() }

    override suspend fun upsert(checkIn: CheckIn): CheckInValidation {
        val validation = validator.validate(checkIn, clock.today())
        if (validation is CheckInValidation.Valid) {
            checkInDao.upsert(checkIn.toEntity())
        }
        return validation
    }
}
