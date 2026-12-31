package com.raul.lockin.core.data.importer

import com.google.common.truth.Truth.assertThat
import java.time.Instant
import org.junit.Test

class ImportStatusStoreTest {

    @Test
    fun `a failure is visible until a later result clears it`() {
        val store = ImportStatusStore()
        val at = Instant.parse("2026-11-14T08:00:00Z")

        store.report(ImportResult.Failed("io"), at)
        assertThat(store.failure.value!!.reason).isEqualTo("io")

        store.report(ImportResult.Success(0, 0, 0, at, at), at)
        assertThat(store.failure.value).isNull()
    }

    @Test
    fun `no permission does not keep an old failure`() {
        val store = ImportStatusStore()
        store.report(ImportResult.Failed("io"), Instant.EPOCH)

        store.report(ImportResult.NoPermission, Instant.EPOCH)

        assertThat(store.failure.value).isNull()
    }
}
