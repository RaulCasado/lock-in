package com.raul.lockin.core.platform.export

import android.content.Context
import androidx.core.net.toUri
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Writes a user-chosen SAF document so no storage permission is requested. */
interface FileExporter {
    suspend fun writeText(uri: String, mimeType: String, text: String): Boolean
}

@Singleton
class AndroidFileExporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FileExporter {

    override suspend fun writeText(uri: String, mimeType: String, text: String): Boolean = withContext(ioDispatcher) {
        try {
            val target = uri.toUri()
            context.contentResolver.openOutputStream(target, "wt")?.bufferedWriter()?.use { writer ->
                writer.write(text)
                writer.flush()
                true
            } ?: false
        } catch (expected: IOException) {
            reportFailure("FileExporter", expected)
            false
        } catch (expected: SecurityException) {
            reportFailure("FileExporter", expected)
            false
        } catch (expected: IllegalArgumentException) {
            reportFailure("FileExporter", expected)
            false
        }
    }
}
