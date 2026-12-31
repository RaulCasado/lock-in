package com.raul.lockin.core.data.repository

import com.raul.lockin.core.data.db.dao.PauseEventDao
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface PauseEventRepository {
    suspend fun record(event: PauseEvent)
    fun observeSince(from: Instant): Flow<List<PauseEvent>>
}

@Singleton
class RoomPauseEventRepository @Inject constructor(private val dao: PauseEventDao) : PauseEventRepository {

    override suspend fun record(event: PauseEvent) {
        dao.insert(
            PauseEventEntity(
                timestamp = event.timestamp.toEpochMilli(),
                packageName = event.packageName,
                surface = event.surface?.name,
                reason = event.reason.name,
                action = event.action.name,
                durationSec = event.durationSec,
            ),
        )
    }

    override fun observeSince(from: Instant): Flow<List<PauseEvent>> =
        dao.observeSince(from.toEpochMilli()).map { list -> list.mapNotNull(::toModel) }

    private fun toModel(entity: PauseEventEntity): PauseEvent? {
        val reason = PauseReason.entries.firstOrNull { it.name == entity.reason } ?: return null
        val action = PauseAction.entries.firstOrNull { it.name == entity.action } ?: return null
        val surface = entity.surface?.let { name -> SurfaceType.entries.firstOrNull { it.name == name } }
        return PauseEvent(
            timestamp = Instant.ofEpochMilli(entity.timestamp),
            packageName = entity.packageName,
            surface = surface,
            reason = reason,
            action = action,
            durationSec = entity.durationSec,
        )
    }
}
