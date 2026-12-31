package com.raul.lockin.work

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.UsageImporter
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageImportWorkerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `success finishes the worker`() {
        assertThat(work(ImportResult.Success(0, 0, 0, Instant.EPOCH, Instant.EPOCH)))
            .isEqualTo(ListenableWorker.Result.success())
    }

    @Test
    fun `no permission succeeds and is not retried in a loop`() {
        assertThat(work(ImportResult.NoPermission)).isEqualTo(ListenableWorker.Result.success())
    }

    @Test
    fun `user locked retries with backoff`() {
        assertThat(work(ImportResult.UserLocked)).isEqualTo(ListenableWorker.Result.retry())
    }

    @Test
    fun `failed import retries`() {
        assertThat(work(ImportResult.Failed("io"))).isEqualTo(ListenableWorker.Result.retry())
    }

    @Test
    fun `user locked stops retrying once the attempts are used up`() {
        assertThat(work(ImportResult.UserLocked, attempts = 2)).isEqualTo(ListenableWorker.Result.retry())
        assertThat(work(ImportResult.UserLocked, attempts = 3)).isEqualTo(ListenableWorker.Result.failure())
    }

    @Test
    fun `failed import stops retrying once the attempts are used up`() {
        assertThat(work(ImportResult.Failed("io"), attempts = 2)).isEqualTo(ListenableWorker.Result.retry())
        assertThat(work(ImportResult.Failed("io"), attempts = 3)).isEqualTo(ListenableWorker.Result.failure())
    }

    @Test
    fun `up to date finishes`() {
        assertThat(work(ImportResult.UpToDate)).isEqualTo(ListenableWorker.Result.success())
    }

    @Test
    fun `user present and screen on are import triggers`() {
        assertThat(ImportTriggers.shouldEnqueue(Intent.ACTION_USER_PRESENT)).isTrue()
        assertThat(ImportTriggers.shouldEnqueue(Intent.ACTION_SCREEN_ON)).isTrue()
        assertThat(ImportTriggers.shouldEnqueue(Intent.ACTION_TIME_TICK)).isFalse()
        assertThat(ImportTriggers.intentFilter().countActions()).isEqualTo(2)
    }

    private fun work(result: ImportResult, attempts: Int = 0): ListenableWorker.Result = runBlocking {
        val importer = object : UsageImporter {
            override suspend fun import(): ImportResult = result
        }
        val worker = TestListenableWorkerBuilder<UsageImportWorker>(context)
            .setRunAttemptCount(attempts)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = UsageImportWorker(appContext, workerParameters, importer)
                },
            )
            .build()
        worker.doWork()
    }
}
