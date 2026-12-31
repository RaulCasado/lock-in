package com.raul.lockin.core.data.repository

import androidx.room.withTransaction
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.dao.CheckInDao
import com.raul.lockin.core.data.db.dao.DailyMetricsDao
import com.raul.lockin.core.data.db.dao.PauseEventDao
import com.raul.lockin.core.data.db.dao.UsageEventDao
import com.raul.lockin.core.data.db.dao.UsageSessionDao
import com.raul.lockin.core.domain.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.withLock

@Singleton
class RoomDataMaintenanceRepository @Inject constructor(
    private val database: LockInDatabase,
    private val usageEventDao: UsageEventDao,
    private val usageSessionDao: UsageSessionDao,
    private val dailyMetricsDao: DailyMetricsDao,
    private val checkInDao: CheckInDao,
    private val pauseEventDao: PauseEventDao,
    private val importStateStore: ImportStateStore,
    private val resetCoordinator: DataResetCoordinator,
    private val clock: Clock,
) : DataMaintenanceRepository {

    override suspend fun deleteMeasurements() {
        resetCoordinator.withLock {
            // Cursors first: if DataStore fails, Room stays untouched.
            importStateStore.markReset(clock.now())
            // Same lock as the importer: it cannot commit after this delete.
            database.withTransaction {
                usageEventDao.deleteAll()
                usageSessionDao.deleteAll()
                dailyMetricsDao.deleteAll()
                checkInDao.deleteAll()
                pauseEventDao.deleteAll()
            }
        }
    }
}
