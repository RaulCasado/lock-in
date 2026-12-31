package com.raul.lockin.core.data.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Serializes imports and measurement deletion. The importer holds the lock while it reads and
 * commits, so a delete cannot race with an in-flight import.
 */
@Singleton
class DataResetCoordinator @Inject constructor() {
    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
