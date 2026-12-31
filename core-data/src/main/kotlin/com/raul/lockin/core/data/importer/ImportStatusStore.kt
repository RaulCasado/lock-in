package com.raul.lockin.core.data.importer

import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ImportFailure(val reason: String, val at: Instant)

@Singleton
class ImportStatusStore @Inject constructor() {
    private val mutableFailure = MutableStateFlow<ImportFailure?>(null)
    val failure: StateFlow<ImportFailure?> = mutableFailure.asStateFlow()

    fun report(result: ImportResult, at: Instant) {
        mutableFailure.value = if (result is ImportResult.Failed) {
            ImportFailure(result.reason, at)
        } else {
            null
        }
    }

    fun clear() {
        mutableFailure.value = null
    }
}
