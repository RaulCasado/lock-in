package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.datastore.StoreKeys.LAST_IMPORT
import com.raul.lockin.core.data.datastore.StoreKeys.ONBOARDING_DONE
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.model.rules.SurfaceType
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class ConfigDataStoreTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var health: StoreHealth
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-config").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(directory, "config.preferences_pb") },
        )
        health = StoreHealth()
        clock = TestClock()
        store = ConfigDataStore(dataStore, health, clock)
    }

    @After
    fun tearDown() {
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `defaults are returned when no config exists`() = runTest {
        val config = store.config.first()

        assertThat(config.onboardingDone).isFalse()
        assertThat(config.settings.preset).isEqualTo(Preset.BALANCED)
        assertThat(config.settings.homePackages).isEmpty()
        assertThat(config.settings.leisurePackages).isEmpty()
        assertThat(config.settings.scroll).isEqualTo(ScrollClosure())
        assertThat(config.messages).hasSize(11)
        assertThat(health.corruption.value).isFalse()
    }

    @Test
    fun `onboarding stores done and the chosen preset`() = runTest {
        store.completeOnboarding(Preset.STRICT)

        val config = store.config.first()
        assertThat(config.onboardingDone).isTrue()
        assertThat(config.settings.preset).isEqualTo(Preset.STRICT)
    }

    @Test
    fun `onboarding applies the preset to strictness and to every app`() = runTest {
        store.completeOnboarding(Preset.STRICT)

        val config = store.config.first()
        assertThat(config.settings.strictness).isEqualTo(Strictness.STRICT)
        assertThat(config.appConfigs).isNotEmpty()
        assertThat(config.appConfigs.map { it.pauseSeconds }.distinct()).containsExactly(20)
    }

    @Test
    fun `settings updates are atomic and persisted`() = runTest {
        store.updateSettings { it.copy(themeMode = ThemeMode.DARK, firstHourMinutes = 90) }

        val settings = store.settings.first()
        assertThat(settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(settings.firstHourMinutes).isEqualTo(90)
    }

    @Test
    fun `app configs and messages are persisted`() = runTest {
        val app = AppConfig(packageName = "com.example", label = "Example", pauseSeconds = 12)
        val message = Message("custom", MessageTone.COMPASSIONATE, "Respira", isDefault = false)
        store.updateAppConfigs(listOf(app))
        store.updateMessages(listOf(message))

        val config = store.config.first()
        assertThat(config.appConfigs.single { it.packageName == "com.example" }.pauseSeconds).isEqualTo(12)
        assertThat(config.messages.single().text).isEqualTo("Respira")
    }

    @Test
    fun `weekly reviews are upserted by ISO week`() = runTest {
        val first = review("2026-W46", "a")
        val second = review("2026-W46", "b")
        store.saveWeeklyReview(first)
        store.saveWeeklyReview(second)

        val reviews = store.config.first().weeklyReviews
        assertThat(reviews).hasSize(1)
        assertThat(reviews.single().achievement).isEqualTo("b")
    }

    @Test
    fun `last import is stored separately`() = runTest {
        val instant = Instant.parse("2026-11-14T08:05:00Z")
        store.setLastImport(instant)

        assertThat(store.lastImport.first()).isEqualTo(instant)
        assertThat(store.config.first().settings).isEqualTo(AppSettings())
    }

    @Test
    fun `corrupt json falls back to defaults and raises the visible signal`() = runTest {
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = "{not-json" }

        val config = store.config.first()

        assertThat(config.settings).isEqualTo(AppSettings())
        assertThat(health.corruption.value).isTrue()
        store.dismissCorruption()
        assertThat(health.corruption.value).isFalse()
    }

    @Test
    fun `a future config version falls back instead of crashing`() = runTest {
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = "{\"version\":99}" }

        val config = store.config.first()

        assertThat(config.settings).isEqualTo(AppSettings())
        assertThat(health.corruption.value).isTrue()
    }

    @Test
    fun `onboarding preset is used for a legacy store without config json`() = runTest {
        dataStore.edit { preferences ->
            preferences[ONBOARDING_DONE] = true
            preferences[LAST_IMPORT] = 1_000L
            preferences[StoreKeys.ONBOARDING_PRESET] = Preset.SOFT.name
        }

        val config: LockInConfig = store.config.first()

        assertThat(config.onboardingDone).isTrue()
        assertThat(config.settings.preset).isEqualTo(Preset.SOFT)
    }

    @Test
    fun `markReset writes both cursors in one edit`() = runTest {
        val instant = Instant.parse("2026-11-14T08:05:00Z")

        store.markReset(instant)

        assertThat(store.lastImport.first()).isEqualTo(instant)
        assertThat(store.discardBefore.first()).isEqualTo(instant)
    }

    @Test
    fun `default apps are seeded`() = runTest {
        val apps = store.config.first().appConfigs
        assertThat(apps).hasSize(7)
        assertThat(apps.all { !it.enabled }).isTrue()
    }

    @Test
    fun `un archivo antiguo con una app ajena la conserva con su nombre pausa y ocio`() = runTest {
        val legacy = """{"version":1,"settings":{"leisurePackages":["com.example.juego"]},"apps":[""" +
            """{"packageName":"com.example.juego","label":"Juego","enabled":true,"pauseEnabled":true,""" +
            """"pauseSeconds":17,"dailyBudgetMinutes":25,"blockMode":"WHOLE_APP"}],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = legacy }

        val config = store.config.first()
        val app = config.appConfigs.single { it.packageName == "com.example.juego" }

        assertThat(app.label).isEqualTo("Juego")
        assertThat(app.pauseSeconds).isEqualTo(17)
        assertThat(app.enabled).isTrue()
        assertThat(app.dailyBudgetMinutes).isEqualTo(25)
        assertThat(config.settings.leisurePackagesOn(clock.today())).contains("com.example.juego")
        assertThat(config.settings.leisurePackages).contains("com.instagram.android")
        assertThat(health.corruption.value).isFalse()
    }

    @Test
    fun `una lista de ocio guardada en la version 2 se lee tal cual sin anadir el catalogo`() = runTest {
        store.updateSettings { it.copy(leisurePackages = listOf("com.zhiliaoapp.musically")) }

        val leisure = store.config.first().settings.leisurePackagesOn(clock.today())
        assertThat(leisure).containsExactly("com.zhiliaoapp.musically")
    }

    @Test
    fun `the shared leisure budget survives a round trip`() = runTest {
        store.updateSettings { it.copy(leisureBudgetMinutes = 240) }
        assertThat(store.config.first().settings.leisureBudgetMinutes).isEqualTo(240)

        store.updateSettings { it.copy(leisureBudgetMinutes = null) }
        assertThat(store.config.first().settings.leisureBudgetMinutes).isEqualTo(240)
        clock.advanceSeconds(24 * 60 * 60)
        assertThat(store.config.first().settings.leisureBudgetMinutes).isNull()
    }

    @Test
    fun `catalogue apps missing from a stored list are added disabled`() = runTest {
        val tiktok = AppConfig(packageName = "com.zhiliaoapp.musically", label = "TikTok", enabled = true)
        store.updateAppConfigs(listOf(tiktok))

        val apps = store.config.first().appConfigs
        assertThat(apps.first()).isEqualTo(
            tiktok.copy(
                enabled = true,
                pauseEnabled = true,
                pauseSeconds = 10,
                dailyBudgetMinutes = null,
                fallbackBlockWholeApp = true,
                disabledSurfaces = emptyList(),
            ),
        )
        val reddit = apps.single { it.packageName == "com.reddit.frontpage" }
        assertThat(reddit.enabled).isFalse()
        assertThat(apps.map { it.packageName }).containsNoDuplicates()
    }

    @Test
    fun `a stored default message with the old exact text migrates to the new text`() = runTest {
        val old = Message(
            id = "onesec_default",
            tone = MessageTone.NEUTRAL,
            text = "Es hora de respirar profundamente…",
            enabled = true,
            isDefault = true,
        )
        store.updateMessages(listOf(old))

        val migrated = store.config.first().messages.single()

        assertThat(migrated.text).isEqualTo("Respira. Luego decides.")
        assertThat(migrated.enabled).isTrue()
    }

    @Test
    fun `a message edited by the user is kept as it is`() = runTest {
        val edited = Message(
            id = "direct_1",
            tone = MessageTone.DIRECT,
            text = "Mi motivo propio",
            enabled = false,
            isDefault = true,
        )
        store.updateMessages(listOf(edited))

        val kept = store.config.first().messages.single()

        assertThat(kept.text).isEqualTo("Mi motivo propio")
        assertThat(kept.enabled).isFalse()
    }

    @Test
    fun `a disabled old default migrates and stays disabled`() = runTest {
        val old = Message(
            id = "hard_1",
            tone = MessageTone.HARD,
            text = "Tu tiempo no vuelve. ¿De verdad lo vas a gastar aquí?",
            enabled = false,
            isDefault = true,
        )
        store.updateMessages(listOf(old))

        val migrated = store.config.first().messages.single()

        assertThat(migrated.text).isEqualTo("Otra vez aquí. ¿Qué estás evitando?")
        assertThat(migrated.enabled).isFalse()
    }

    @Test
    fun `una configuracion antigua con calibracion se lee entera y el registro se borra al cambiar`() = runTest {
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        dataStore.edit { preferences ->
            preferences[CONFIG_JSON] = LEGACY_ACTIVE_CONFIG
            preferences[StoreKeys.WANTED_JSON] = LEGACY_WANTED_CONFIG
            preferences[StoreKeys.WANTED_AT] = Instant.parse("2026-11-15T09:00:00Z").toEpochMilli()
            preferences[StoreKeys.CALIBRATION_LOG] = LEGACY_LOG
        }
        val active = store.config.first()
        assertThat(active.settings).isEqualTo(LEGACY_ACTIVE_SETTINGS)
        assertThat(active.appConfigs.single { it.packageName == "com.instagram.android" }).isEqualTo(LEGACY_ACTIVE_APP)
        assertThat(active.messages.single { it.id == "m" }).isEqualTo(Message("m", MessageTone.COMPASSIONATE, "Hola"))
        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(wanted.config.settings).isEqualTo(LEGACY_WANTED_SETTINGS)
        assertThat(wanted.config.appConfigs.single { it.packageName == "com.instagram.android" }).isEqualTo(LEGACY_WANTED_APP)
        assertThat(wanted.config.messages.single { it.id == "m" }).isEqualTo(Message("m", MessageTone.DIRECT, "Espera"))
        store.updateSettings { it.copy(firstHourMinutes = 60) }
        assertThat(dataStore.data.first()[StoreKeys.CALIBRATION_LOG]).isNull()
    }

    @Test
    fun `grayscale previous state is stored as json`() = runTest {
        store.saveGrayscalePrevious(enabled = true, mode = 0)

        val previous = store.grayscalePrevious.first()
        assertThat(previous!!.enabled).isTrue()
        assertThat(previous.mode).isEqualTo(0)
    }

    @Test
    fun `bajar la intensidad espera hasta las 24 h y llega`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(23 * 60 * 60 + 59 * 60)

        val before = store.wanted.first()
        assertThat(before.active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(before.config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(before.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.STRICT)

        clock.advanceSeconds(60)
        val after = store.wanted.first()
        assertThat(after.active.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(after.config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(after.startsAt).isNull()
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.SOFT)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `el cambio pendiente llega al que ya escucha sin reiniciar`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)

        store.config.test {
            assertThat(awaitItem().settings.preset).isEqualTo(Preset.STRICT)
            clock.advanceSeconds(24 * 60 * 60)
            advanceTimeBy(2_000)
            assertThat(awaitItem().settings.preset).isEqualTo(Preset.SOFT)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `bajar la intensidad llega al crear el almacen de nuevo`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(24 * 60 * 60)

        val reopened = ConfigDataStore(dataStore, StoreHealth(), clock)

        assertThat(reopened.config.first().settings.preset).isEqualTo(Preset.SOFT)
        assertThat(reopened.wanted.first().startsAt).isNull()
    }

    @Test
    fun `un segundo cambio que afloja vuelve a contar 24 h`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        store.updateSettings { it.copy(leisureBudgetMinutes = 240) }
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(10 * 60 * 60)
        store.updateSettings { it.copy(leisureBudgetMinutes = null) }

        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T19:00:00Z"))
        assertThat(wanted.active.settings.leisureBudgetMinutes).isEqualTo(240)
        assertThat(wanted.config.settings.leisureBudgetMinutes).isNull()

        clock.advanceSeconds(14 * 60 * 60)
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.STRICT)
        assertThat(store.config.first().settings.leisureBudgetMinutes).isEqualTo(240)
        clock.advanceSeconds(10 * 60 * 60)
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.SOFT)
        assertThat(store.config.first().settings.leisureBudgetMinutes).isNull()
    }

    @Test
    fun `un cambio que endurece no mueve el plazo`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(60 * 60)
        store.updateSettings { it.copy(leisureBudgetMinutes = 180) }

        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(wanted.active.settings.leisureBudgetMinutes).isEqualTo(180)
        assertThat(wanted.active.settings.preset).isEqualTo(Preset.STRICT)

        clock.advanceSeconds(23 * 60 * 60)
        val arrived = store.config.first()
        assertThat(arrived.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(arrived.settings.leisureBudgetMinutes).isEqualTo(180)
    }

    @Test
    fun `volver al valor vigente cancela lo pendiente`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        store.setPreset(Preset.STRICT)

        val wanted = store.wanted.first()
        assertThat(wanted.active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(wanted.config.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(wanted.startsAt).isNull()
        val preferences = dataStore.data.first()
        assertThat(preferences[StoreKeys.WANTED_JSON]).isNull()
        assertThat(preferences[StoreKeys.WANTED_AT]).isNull()
    }

    @Test
    fun `mensajes y tema valen ya con algo pendiente y no se pierden al llegar`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        store.updateSettings { it.copy(themeMode = ThemeMode.DARK) }
        store.updateMessages { it + Message("custom", MessageTone.HARD, "Respira", isDefault = false) }

        val pending = store.wanted.first()
        assertThat(pending.active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(pending.config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(pending.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(store.config.first().settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(store.config.first().messages.map { it.id }).contains("custom")

        clock.advanceSeconds(24 * 60 * 60)
        val arrived = store.config.first()
        assertThat(arrived.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(arrived.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(arrived.messages.map { it.id }).contains("custom")
    }

    @Test
    fun `cambiar de intensidad varias veces respeta una app sin limite`() = runTest {
        checkPresetChangesRespectUnlimited(store, clock)
    }

    @Test
    fun `Firme a Suave no toca hoy la pausa ni el limite de las apps`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)

        val active = store.config.first()
        assertThat(active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(active.appConfigs.map { it.pauseSeconds }.distinct()).containsExactly(20)
        assertThat(active.appConfigs.map { it.dailyBudgetMinutes }.distinct()).containsExactly(30)
        val desired = store.wanted.first().config
        assertThat(desired.appConfigs.map { it.pauseSeconds }.distinct()).containsExactly(10)
        assertThat(desired.appConfigs.map { it.dailyBudgetMinutes }.distinct()).containsExactly(60)

        clock.advanceSeconds(24 * 60 * 60)
        val arrived = store.config.first()
        assertThat(arrived.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(arrived.appConfigs.map { it.pauseSeconds }.distinct()).containsExactly(10)
        assertThat(arrived.appConfigs.map { it.dailyBudgetMinutes }.distinct()).containsExactly(60)
    }

    @Test
    fun `Suave pendiente a Firme cancela y todo queda igual que al principio`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        val before = store.config.first()
        store.setPreset(Preset.SOFT)
        store.setPreset(Preset.STRICT)

        assertThat(store.config.first()).isEqualTo(before)
        assertThat(store.wanted.first().startsAt).isNull()
    }

    @Test
    fun `con la hora automatica apagada no llega y al encenderla si`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.automatic = false
        clock.advanceSeconds(25 * 60 * 60)

        val waiting = store.wanted.first()
        assertThat(waiting.active.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(waiting.config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.STRICT)

        clock.automatic = true
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.SOFT)
        assertThat(store.wanted.first().startsAt).isNull()
    }

    @Test
    fun `completar la bienvenida escribe directo y borra lo pendiente`() = runTest {
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        assertThat(store.wanted.first().startsAt).isNotNull()

        store.completeOnboarding(Preset.STRICT)

        val config = store.config.first()
        assertThat(config.onboardingDone).isTrue()
        assertThat(config.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(store.wanted.first().startsAt).isNull()
    }

    @Test
    fun `un config_json antiguo con plan y repeticiones se sigue leyendo`() = runTest {
        val old = """{"version":1,"settings":{"preset":"SOFT","themeMode":"DARK","firstHourMinutes":90},""" +
            """"plan":{"startDate":"2026-11-14","phaseLengthDays":7,"lastPhaseLengthDays":9,""" +
            """"repeats":[{"phaseIndex":1,"recordedOn":"2026-11-20"}]},""" +
            """"apps":[{"packageName":"com.instagram.android","label":"Instagram","enabled":true,"pauseSeconds":12}],""" +
            """"messages":[],"weeklyReviews":[{"isoWeek":"2026-W46","weekStart":"2026-11-09","achievement":"Caminé",""" +
            """"pattern":"Noche","experiment":"Cargar fuera","savedAtEpochMilli":1763150400000}]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val config = store.config.first()

        assertThat(config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(config.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(config.settings.firstHourMinutes).isEqualTo(90)
        assertThat(config.appConfigs.single { it.packageName == "com.instagram.android" }.pauseSeconds).isEqualTo(12)
        assertThat(config.weeklyReviews.single().achievement).isEqualTo("Caminé")
        assertThat(config.onboardingDone).isFalse()
        assertThat(store.wanted.first().startsAt).isNull()
    }

    @Test
    fun `una deseada ilegible se descarta y manda la vigente`() = runTest {
        store.updateSettings { it.copy(themeMode = ThemeMode.DARK) }
        dataStore.edit { preferences ->
            preferences[StoreKeys.WANTED_JSON] = "{roto"
            preferences[StoreKeys.WANTED_AT] = 0L
        }

        val wanted = store.wanted.first()

        assertThat(wanted.active.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(wanted.config.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(wanted.startsAt).isNull()
    }

    @Test
    fun `escribir con lo pendiente vencido lo aplica antes de nada`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(25 * 60 * 60)
        store.updateSettings { it.copy(themeMode = ThemeMode.DARK) }

        val config = store.config.first()
        assertThat(config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(config.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(store.wanted.first().startsAt).isNull()
    }

    @Test
    fun `una app anadida y quitada el mismo dia la sigue contando al llegar`() = runTest {
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.updateSettings { it.withLeisure("com.example", counts = true, today = clock.today()) }
        assertThat(store.config.first().settings.leisurePackagesOn(LocalDate.of(2026, 11, 14)))
            .contains("com.example")

        store.updateSettings { it.withLeisure("com.example", counts = false, today = clock.today()) }
        assertThat(store.config.first().settings.leisurePackagesOn(LocalDate.of(2026, 11, 14)))
            .contains("com.example")
        assertThat(store.wanted.first().startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))

        clock.advanceSeconds(24 * 60 * 60)
        val arrived = store.config.first().settings
        assertThat(arrived.leisurePackagesOn(LocalDate.of(2026, 11, 14))).contains("com.example")
        assertThat(arrived.leisurePackagesOn(LocalDate.of(2026, 11, 15))).doesNotContain("com.example")
    }

    @Test
    fun `dejar de bloquear Historias espera y volver a bloquear Reels vale ya`() = runTest {
        val packageName = "com.instagram.android"
        store.updateAppConfigs { apps ->
            apps.map { if (it.packageName == packageName) it.copy(disabledSurfaces = listOf(SurfaceType.REELS)) else it }
        }
        clock.advanceSeconds(24 * 60 * 60)
        val initial = store.config.first().appConfigs.single { it.packageName == packageName }
        assertThat(initial.disabledSurfaces).containsExactly(SurfaceType.REELS)

        clock.set(LocalDateTime.of(2026, 11, 16, 10, 0))
        store.updateAppConfigs { apps ->
            apps.map { if (it.packageName == packageName) it.copy(disabledSurfaces = listOf(SurfaceType.STORIES)) else it }
        }

        val active = store.config.first().appConfigs.single { it.packageName == packageName }
        assertThat(active.disabledSurfaces).isEmpty()
        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-17T09:00:00Z"))
        assertThat(wanted.config.appConfigs.single { it.packageName == packageName }.disabledSurfaces)
            .containsExactly(SurfaceType.STORIES)

        clock.advanceSeconds(24 * 60 * 60)
        val arrived = store.config.first().appConfigs.single { it.packageName == packageName }
        assertThat(arrived.disabledSurfaces).containsExactly(SurfaceType.STORIES)
    }

    @Test
    fun `seis apps del inicio guardadas se conservan en el mismo orden`() = runTest {
        val saved = listOf("com.uno", "com.dos", "com.tres", "com.cuatro", "com.cinco", "com.seis")
        store.updateSettings { it.copy(homePackages = saved) }

        assertThat(store.config.first().settings.homePackages).containsExactlyElementsIn(saved).inOrder()
    }

    @Test
    fun `un archivo antiguo sin apps del inicio se queda sin apps`() = runTest {
        val old = """{"version":1,"settings":{"preset":"SOFT"},"plan":{},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = old }

        val settings = store.config.first().settings
        assertThat(settings.homePackages).isEmpty()
    }

    @Test
    fun `una lista de apps del inicio vacia se queda vacia`() = runTest {
        store.updateSettings { it.copy(homePackages = emptyList()) }

        assertThat(store.config.first().settings.homePackages).isEmpty()
    }

    @Test
    fun `cambiar las apps del inicio con algo pendiente no reinicia ni adelanta el plazo`() = runTest {
        store.completeOnboarding(Preset.STRICT)
        clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
        store.setPreset(Preset.SOFT)
        clock.advanceSeconds(60 * 60)
        store.updateSettings { it.copy(homePackages = listOf("com.a")) }

        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(wanted.active.settings.homePackages).containsExactly("com.a")
        assertThat(wanted.config.settings.preset).isEqualTo(Preset.SOFT)
        assertThat(store.config.first().settings.homePackages).containsExactly("com.a")

        clock.advanceSeconds(23 * 60 * 60)
        assertThat(store.config.first().settings.preset).isEqualTo(Preset.SOFT)
    }
}

private const val LEGACY_ACTIVE_CONFIG = """{"version":1,"settings":{"preset":"STRICT","themeMode":"DARK","strictness":"STRICT",""" +
    """"firstHourMinutes":90,"messageTone":"HARD","leisureBudgetMinutes":180,"calibrationMode":true,""" +
    """"calibrationUntilEpochMilli":1763150400000},""" +
    """"apps":[{"packageName":"com.instagram.android","label":"Instagram","enabled":true,"pauseSeconds":12,""" +
    """"disabledSurfaces":["STORIES"],"dailyBudgetMinutes":25}],""" +
    """"messages":[{"id":"m","tone":"COMPASSIONATE","text":"Hola","enabled":true}],"weeklyReviews":[]}"""

private const val LEGACY_WANTED_CONFIG = """{"version":1,"settings":{"preset":"SOFT","themeMode":"LIGHT","strictness":"SOFT",""" +
    """"firstHourMinutes":60,"messageTone":"DIRECT","leisureBudgetMinutes":120,"calibrationMode":false,""" +
    """"calibrationUntilEpochMilli":1763236800000},""" +
    """"apps":[{"packageName":"com.instagram.android","label":"Instagram","enabled":true,"pauseSeconds":10,"dailyBudgetMinutes":60}],""" +
    """"messages":[{"id":"m","tone":"DIRECT","text":"Espera","enabled":true}],"weeklyReviews":[]}"""

private const val LEGACY_LOG =
    """[{"timestampEpochMilli":1,"packageName":"com.example","viewId":"view","bounds":"0,0,1,1"}]"""

private val LEGACY_ACTIVE_SETTINGS = AppSettings(
    preset = Preset.STRICT,
    themeMode = ThemeMode.DARK,
    strictness = Strictness.STRICT,
    firstHourMinutes = 90,
    messageTone = MessageTone.HARD,
    scroll = ScrollClosure(enabled = true),
    leisurePackages = LeisureApps.defaultPackages,
    leisureBudgetMinutes = 180,
)

private val LEGACY_ACTIVE_APP = AppConfig(
    packageName = "com.instagram.android",
    label = "Instagram",
    pauseSeconds = 12,
    dailyBudgetMinutes = 25,
    disabledSurfaces = listOf(SurfaceType.STORIES),
)

private val LEGACY_WANTED_SETTINGS = AppSettings(
    preset = Preset.SOFT,
    themeMode = ThemeMode.LIGHT,
    strictness = Strictness.SOFT,
    firstHourMinutes = 60,
    messageTone = MessageTone.DIRECT,
    scroll = ScrollClosure(enabled = true),
    leisurePackages = LeisureApps.defaultPackages,
    leisureBudgetMinutes = 120,
)

private val LEGACY_WANTED_APP = AppConfig(
    packageName = "com.instagram.android",
    label = "Instagram",
    pauseSeconds = 10,
    dailyBudgetMinutes = 60,
)

private fun review(isoWeek: String, achievement: String) = WeeklyReview(
    isoWeek = isoWeek,
    weekStart = LocalDate.of(2026, 11, 9),
    achievement = achievement,
    pattern = "pattern",
    experiment = "experiment",
    savedAt = Instant.parse("2026-11-14T20:00:00Z"),
)

private suspend fun checkPresetChangesRespectUnlimited(store: ConfigDataStore, clock: TestClock) {
    val instagram = "com.instagram.android"
    store.completeOnboarding(Preset.SOFT)
    assertThat(store.config.first().appConfigs.map { it.dailyBudgetMinutes }.distinct()).containsExactly(60)

    clock.set(LocalDateTime.of(2026, 11, 14, 10, 0))
    store.updateAppConfigs { apps ->
        apps.map { if (it.packageName == instagram) it.copy(dailyBudgetMinutes = null) else it }
    }
    clock.advanceSeconds(24 * 60 * 60)
    assertThat(store.config.first().appConfigs.single { it.packageName == instagram }.dailyBudgetMinutes).isNull()
    store.setPreset(Preset.BALANCED)

    val raised = store.config.first().appConfigs
    assertThat(raised.single { it.packageName == instagram }.dailyBudgetMinutes).isNull()
    assertThat(raised.filter { it.packageName != instagram }.map { it.dailyBudgetMinutes }.distinct()).containsExactly(45)

    store.setPreset(Preset.SOFT)
    val wanted = store.wanted.first().config.appConfigs
    assertThat(wanted.single { it.packageName == instagram }.dailyBudgetMinutes).isNull()
    assertThat(wanted.filter { it.packageName != instagram }.map { it.dailyBudgetMinutes }.distinct()).containsExactly(60)
    clock.advanceSeconds(24 * 60 * 60)

    val arrived = store.config.first().appConfigs
    assertThat(arrived.single { it.packageName == instagram }.dailyBudgetMinutes).isNull()
    assertThat(arrived.filter { it.packageName != instagram }.map { it.dailyBudgetMinutes }.distinct()).containsExactly(60)
}
