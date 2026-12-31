package com.raul.lockin.core.platform.protection

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import com.raul.lockin.core.model.protection.ExitCause
import com.raul.lockin.core.model.protection.ProcessExit
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

interface ProcessExitReader {
    fun lastExit(): ProcessExit?
}

@Singleton
class AndroidProcessExitReader @Inject constructor(@param:ApplicationContext private val context: Context) : ProcessExitReader {

    override fun lastExit(): ProcessExit? {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return null
        val info = try {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull()
        } catch (expected: SecurityException) {
            reportFailure("ProcessExitReader", expected)
            null
        } ?: return null
        return ProcessExit(
            at = Instant.ofEpochMilli(info.timestamp),
            cause = ExitCauses.classify(info.reason, info.description),
            detail = info.description,
        )
    }
}

object ExitCauses {
    /** HyperOS reports cleaners as REASON_OTHER with descriptions like "OneKeyClean" or "camera boost". */
    private val cleanerWords = listOf("clean", "boost", "swipe", "recent")

    fun classify(reason: Int, description: String?): ExitCause = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> ExitCause.LOW_MEMORY

        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> ExitCause.CRASH

        ApplicationExitInfo.REASON_ANR -> ExitCause.NOT_RESPONDING

        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> ExitCause.FORCE_STOP

        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> ExitCause.APP_UPDATE

        ApplicationExitInfo.REASON_OTHER -> {
            val text = description.orEmpty().lowercase()
            if (cleanerWords.any { it in text }) ExitCause.SYSTEM_CLEANUP else ExitCause.OTHER
        }

        else -> ExitCause.OTHER
    }
}
