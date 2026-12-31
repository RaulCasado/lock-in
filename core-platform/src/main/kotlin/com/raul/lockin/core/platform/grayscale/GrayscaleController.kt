package com.raul.lockin.core.platform.grayscale

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface GrayscaleController {
    suspend fun set(gray: Boolean)
    suspend fun restore()
    fun forgetScroll()
}

@Singleton
class AndroidGrayscaleController @Inject constructor(private val settings: SecureSettings, private val stateStore: GrayscaleStateStore) :
    GrayscaleController {
    private val mutex = Mutex()

    @Volatile private var scrollInFront = false

    override suspend fun set(gray: Boolean) = mutex.withLock {
        scrollInFront = gray
        if (gray) enable() else restoreSaved()
    }

    override suspend fun restore() = mutex.withLock { if (!scrollInFront) restoreSaved() }

    override fun forgetScroll() {
        scrollInFront = false
    }

    private suspend fun enable() {
        if (!settings.hasWritePermission()) return
        val previous = stateStore.read()
        if (previous?.owned == true && isActive()) {
            return
        }
        if (previous?.owned != true) {
            stateStore.save(
                GrayscaleState(
                    enabled = settings.getInt(DALTONIZER_ENABLED, 0) == 1,
                    mode = settings.getInt(DALTONIZER, DEFAULT_MODE),
                    owned = true,
                ),
            )
        }
        settings.putInt(DALTONIZER, MONOCHROME)
        settings.putInt(DALTONIZER_ENABLED, 1)
    }

    private fun isActive(): Boolean = settings.getInt(DALTONIZER_ENABLED, 0) == 1 && settings.getInt(DALTONIZER, DEFAULT_MODE) == MONOCHROME

    private suspend fun restoreSaved() {
        val previous = stateStore.read()?.takeIf { it.owned } ?: return
        if (!settings.hasWritePermission()) return
        val enabledOk = settings.putInt(DALTONIZER_ENABLED, if (previous.enabled) 1 else 0)
        val modeOk = settings.putInt(DALTONIZER, previous.mode)
        if (enabledOk && modeOk) stateStore.clear()
    }

    private companion object {
        const val DALTONIZER = "accessibility_display_daltonizer"
        const val DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
        const val MONOCHROME = 0
        const val DEFAULT_MODE = -1
    }
}
