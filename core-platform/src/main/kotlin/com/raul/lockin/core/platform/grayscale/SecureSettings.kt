package com.raul.lockin.core.platform.grayscale

import android.content.Context
import android.provider.Settings
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.permissions.hasWriteSecureSettingsPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface SecureSettings {
    fun getInt(name: String, default: Int): Int
    fun putInt(name: String, value: Int): Boolean
    fun hasWritePermission(): Boolean
}

@Singleton
class AndroidSecureSettings @Inject constructor(@param:ApplicationContext private val context: Context) : SecureSettings {

    override fun getInt(name: String, default: Int): Int = Settings.Secure.getInt(context.contentResolver, name, default)

    override fun putInt(name: String, value: Int): Boolean = try {
        Settings.Secure.putInt(context.contentResolver, name, value)
    } catch (expected: SecurityException) {
        reportFailure("SecureSettings", expected)
        false
    } catch (expected: IllegalArgumentException) {
        reportFailure("SecureSettings", expected)
        false
    }

    override fun hasWritePermission(): Boolean = context.hasWriteSecureSettingsPermission()
}

data class GrayscaleState(
    val enabled: Boolean,
    val mode: Int,
    val owned: Boolean = false,
)

interface GrayscaleStateStore {
    suspend fun read(): GrayscaleState?
    suspend fun save(state: GrayscaleState)
    suspend fun clear()
}
