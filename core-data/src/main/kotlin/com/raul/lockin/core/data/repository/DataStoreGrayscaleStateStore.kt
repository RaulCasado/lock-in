package com.raul.lockin.core.data.repository

import com.raul.lockin.core.data.datastore.ConfigDataStore
import com.raul.lockin.core.platform.grayscale.GrayscaleState
import com.raul.lockin.core.platform.grayscale.GrayscaleStateStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@Singleton
class DataStoreGrayscaleStateStore @Inject constructor(private val configDataStore: ConfigDataStore) : GrayscaleStateStore {

    override suspend fun read(): GrayscaleState? = configDataStore.grayscalePrevious.first()?.let {
        GrayscaleState(enabled = it.enabled, mode = it.mode, owned = it.owned)
    }

    override suspend fun save(state: GrayscaleState) {
        configDataStore.saveGrayscalePrevious(state.enabled, state.mode, state.owned)
    }

    override suspend fun clear() {
        configDataStore.clearGrayscalePrevious()
    }
}
