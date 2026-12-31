package com.raul.lockin.core.platform.protection

import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.usage.UsageEventReader
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ProtectionLevel {
    ACTIVE,
    DEGRADED,
}

data class ProtectionStatus(
    val level: ProtectionLevel,
    val accessibility: AccessibilityState,
    val usageAccessGranted: Boolean,
    val overlayError: String? = null,
) {
    val healthy: Boolean get() = level == ProtectionLevel.ACTIVE
}

@Singleton
class ProtectionStateStore @Inject constructor() {
    private val mutableOverlayError = MutableStateFlow<String?>(null)
    val overlayError: StateFlow<String?> = mutableOverlayError.asStateFlow()

    private val mutableStatus = MutableStateFlow<ProtectionStatus?>(null)
    val status: StateFlow<ProtectionStatus?> = mutableStatus.asStateFlow()

    fun reportOverlayError(error: String?) {
        mutableOverlayError.value = error
    }

    fun publish(status: ProtectionStatus) {
        mutableStatus.value = status
    }
}

interface ProtectionStatusProvider {
    fun current(): ProtectionStatus
}

@Singleton
class AndroidProtectionStatusProvider @Inject constructor(
    private val accessibilityProbe: AccessibilityProbe,
    private val usageEventReader: UsageEventReader,
    private val stateStore: ProtectionStateStore,
) : ProtectionStatusProvider {

    override fun current(): ProtectionStatus {
        val accessibility = accessibilityProbe.state()
        val usage = usageEventReader.isPermissionGranted()
        val overlayError = stateStore.overlayError.value
        val level = if (accessibility == AccessibilityState.RUNNING && usage && overlayError == null) {
            ProtectionLevel.ACTIVE
        } else {
            ProtectionLevel.DEGRADED
        }
        return ProtectionStatus(
            level = level,
            accessibility = accessibility,
            usageAccessGranted = usage,
            overlayError = overlayError,
        )
    }
}
