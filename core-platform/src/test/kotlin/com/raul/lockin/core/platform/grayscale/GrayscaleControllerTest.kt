package com.raul.lockin.core.platform.grayscale

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class GrayscaleControllerTest {

    @Test
    fun `poner y quitar devuelve lo de antes incluida una correccion de color propia`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 12, DALTONIZER_ENABLED to 1))
        val store = FakeStateStore()
        val controller = AndroidGrayscaleController(settings, store)

        controller.set(true)

        assertThat(settings.values[DALTONIZER]).isEqualTo(0)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(store.state).isEqualTo(GrayscaleState(enabled = true, mode = 12, owned = true))

        controller.set(false)

        assertThat(settings.values[DALTONIZER]).isEqualTo(12)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(store.state).isNull()
    }

    @Test
    fun `apagar el gris desde fuera no pisa la correccion de color del usuario`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 12, DALTONIZER_ENABLED to 1))
        val store = FakeStateStore()
        val controller = AndroidGrayscaleController(settings, store)

        controller.set(true)
        settings.values[DALTONIZER_ENABLED] = 0
        controller.set(true)
        assertThat(settings.values[DALTONIZER]).isEqualTo(0)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)

        controller.set(false)

        assertThat(settings.values[DALTONIZER]).isEqualTo(12)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
    }

    @Test
    fun `veinte set true seguidos escriben una vez`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 11, DALTONIZER_ENABLED to 0))
        val controller = AndroidGrayscaleController(settings, FakeStateStore())

        repeat(20) { controller.set(true) }

        assertThat(settings.putCalls).isEqualTo(2)
        assertThat(settings.values[DALTONIZER]).isEqualTo(0)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
    }

    @Test
    fun `restore con scroll delante no toca nada`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 11, DALTONIZER_ENABLED to 0))
        val store = FakeStateStore()
        val controller = AndroidGrayscaleController(settings, store)
        controller.set(true)
        val writes = settings.putCalls

        controller.restore()

        assertThat(settings.putCalls).isEqualTo(writes)
        assertThat(settings.values[DALTONIZER]).isEqualTo(0)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(store.state).isNotNull()
    }

    @Test
    fun `con un estado guardado y memoria vacia restore devuelve el color`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 5, DALTONIZER_ENABLED to 1))
        val store = FakeStateStore()
        AndroidGrayscaleController(settings, store).set(true)

        AndroidGrayscaleController(settings, store).restore()

        assertThat(settings.values[DALTONIZER]).isEqualTo(5)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(store.state).isNull()
    }

    @Test
    fun `sin estado guardado restore no escribe`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 7, DALTONIZER_ENABLED to 1))
        val controller = AndroidGrayscaleController(settings, FakeStateStore())

        controller.restore()
        controller.set(false)

        assertThat(settings.putCalls).isEqualTo(0)
        assertThat(settings.values[DALTONIZER]).isEqualTo(7)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
    }

    @Test
    fun `un estado guardado que no es nuestro no se toca`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 7, DALTONIZER_ENABLED to 1))
        val foreign = GrayscaleState(enabled = false, mode = 11, owned = false)
        val store = FakeStateStore(foreign)
        val controller = AndroidGrayscaleController(settings, store)

        controller.restore()

        assertThat(settings.putCalls).isEqualTo(0)
        assertThat(settings.values[DALTONIZER]).isEqualTo(7)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(store.state).isEqualTo(foreign)
    }

    @Test
    fun `sin permiso no se cae y no cambia nada`() = runTest {
        val settings = FakeSecureSettings(
            mapOf(DALTONIZER to 11, DALTONIZER_ENABLED to 0),
            permission = false,
            allowWrites = false,
        )
        val store = FakeStateStore()
        val controller = AndroidGrayscaleController(settings, store)

        controller.set(true)
        controller.set(false)
        controller.restore()

        assertThat(settings.values[DALTONIZER]).isEqualTo(11)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(0)
        assertThat(settings.putCalls).isEqualTo(0)
        assertThat(store.state).isNull()
    }

    @Test
    fun `si la escritura falla el estado guardado se conserva para el siguiente intento`() = runTest {
        val settings = FakeSecureSettings(mapOf(DALTONIZER to 12, DALTONIZER_ENABLED to 1), allowWrites = false)
        val store = FakeStateStore()
        val controller = AndroidGrayscaleController(settings, store)

        controller.set(true)
        assertThat(store.state).isEqualTo(GrayscaleState(enabled = true, mode = 12, owned = true))
        assertThat(settings.values[DALTONIZER]).isEqualTo(12)

        settings.allowWrites = true
        controller.set(true)
        assertThat(settings.values[DALTONIZER]).isEqualTo(0)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)

        settings.allowWrites = false
        controller.set(false)
        assertThat(store.state).isEqualTo(GrayscaleState(enabled = true, mode = 12, owned = true))
        assertThat(settings.values[DALTONIZER]).isEqualTo(0)

        settings.allowWrites = true
        controller.restore()
        assertThat(settings.values[DALTONIZER]).isEqualTo(12)
        assertThat(settings.values[DALTONIZER_ENABLED]).isEqualTo(1)
        assertThat(store.state).isNull()
    }

    private class FakeSecureSettings(
        initial: Map<String, Int>,
        private val permission: Boolean = true,
        var allowWrites: Boolean = true,
    ) : SecureSettings {
        val values = initial.toMutableMap()
        var putCalls = 0

        override fun getInt(name: String, default: Int): Int = values[name] ?: default

        override fun putInt(name: String, value: Int): Boolean {
            putCalls += 1
            if (!allowWrites) return false
            values[name] = value
            return true
        }

        override fun hasWritePermission(): Boolean = permission
    }

    private class FakeStateStore(initial: GrayscaleState? = null) : GrayscaleStateStore {
        var state: GrayscaleState? = initial

        override suspend fun read(): GrayscaleState? = state

        override suspend fun save(state: GrayscaleState) {
            this.state = state
        }

        override suspend fun clear() {
            state = null
        }
    }

    private companion object {
        const val DALTONIZER = "accessibility_display_daltonizer"
        const val DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
    }
}
