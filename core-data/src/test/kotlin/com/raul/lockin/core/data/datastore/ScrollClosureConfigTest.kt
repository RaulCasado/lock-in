package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.StoreKeys.CONFIG_JSON
import com.raul.lockin.core.data.datastore.StoreKeys.ONBOARDING_DONE
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.platform.apps.InstalledApp
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class ScrollClosureConfigTest {

    private lateinit var directory: File
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var health: StoreHealth
    private lateinit var clock: TestClock
    private lateinit var store: ConfigDataStore

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("lockin-config-scroll").toFile()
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
    fun `version 1 migrates scroll on and factory leisure in active and pending`() = runTest {
        val v1 = """{"version":1,"settings":{"leisurePackages":["com.example.juego"]},"apps":[],"messages":[]}"""
        val v1Wanted = """{"version":1,"settings":{"preset":"SOFT","leisurePackages":[]},"apps":[],"messages":[]}"""
        dataStore.edit { preferences ->
            preferences[CONFIG_JSON] = v1
            preferences[StoreKeys.WANTED_JSON] = v1Wanted
            preferences[StoreKeys.WANTED_AT] = Instant.parse("2026-11-15T09:00:00Z").toEpochMilli()
        }

        val active = store.config.first()
        assertThat(active.settings.scroll).isEqualTo(ScrollClosure(enabled = true))
        assertThat(active.settings.leisurePackages)
            .containsAtLeast("com.example.juego", "com.instagram.android", "com.reddit.frontpage")
        val wanted = store.wanted.first()
        assertThat(wanted.startsAt).isEqualTo(Instant.parse("2026-11-15T09:00:00Z"))
        assertThat(wanted.config.settings.scroll).isEqualTo(ScrollClosure(enabled = true))
        assertThat(wanted.config.settings.leisurePackages)
            .containsAtLeast("com.instagram.android", "com.twitter.android")
    }

    @Test
    fun `version 1 migration happens before an edit or preset change writes version 2`() = runTest {
        val v1 = """{"version":1,"settings":{"leisurePackages":["com.example.juego"]},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = v1 }

        store.updateSettings { it.copy(themeMode = ThemeMode.DARK) }

        val edited = store.config.first()
        assertThat(edited.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(edited.settings.scroll).isEqualTo(ScrollClosure(enabled = true))
        assertThat(edited.settings.leisurePackages).containsAtLeast("com.example.juego", "com.instagram.android")
        val saved = dataStore.data.first()[CONFIG_JSON].orEmpty()
        assertThat(saved).contains("\"version\":2")

        val pendingV1 = """{"version":1,"settings":{"leisurePackages":[]},"apps":[],"messages":[]}"""
        dataStore.edit { preferences ->
            preferences[CONFIG_JSON] = v1
            preferences[StoreKeys.WANTED_JSON] = pendingV1
            preferences[StoreKeys.WANTED_AT] = Instant.parse("2026-11-15T09:00:00Z").toEpochMilli()
        }
        store.updateSettings { it.copy(notificationsEnabled = false) }

        val afterPending = store.config.first()
        assertThat(afterPending.settings.scroll).isEqualTo(ScrollClosure(enabled = true))
        assertThat(afterPending.settings.leisurePackages).contains("com.instagram.android")
    }

    @Test
    fun `version 2 reads leisure exactly as stored including empty`() = runTest {
        val v2Empty = """{"version":2,"settings":{"leisurePackages":[]},"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = v2Empty }

        assertThat(store.config.first().settings.leisurePackages).isEmpty()
        assertThat(store.config.first().settings.scroll).isEqualTo(ScrollClosure())

        val v2Custom = """{"version":2,"settings":{"leisurePackages":["com.example.uno"],""" +
            """"scroll":{"enabled":true,"minutes":15,"closedMinutes":30,"timesPerDay":null,"opensHour":0,"closesHour":24}},""" +
            """"apps":[],"messages":[]}"""
        dataStore.edit { preferences -> preferences[CONFIG_JSON] = v2Custom }

        val settings = store.config.first().settings
        assertThat(settings.leisurePackages).containsExactly("com.example.uno")
        assertThat(settings.scroll).isEqualTo(
            ScrollClosure(enabled = true, minutes = 15, closedMinutes = 30, timesPerDay = null, opensHour = 0, closesHour = 24),
        )
    }

    @Test
    fun `corrupt json with onboarding done keeps today scroll and factory leisure`() = runTest {
        dataStore.edit { preferences ->
            preferences[CONFIG_JSON] = "{not-json"
            preferences[ONBOARDING_DONE] = true
        }

        val config = store.config.first()

        assertThat(config.settings.scroll).isEqualTo(ScrollClosure(enabled = true))
        assertThat(config.settings.leisurePackages).containsAtLeast("com.instagram.android", "com.reddit.frontpage")
        assertThat(health.corruption.value).isTrue()
    }

    @Test
    fun `completing onboarding saves chosen apps leisure and scroll in one write`() = runTest {
        val selected = listOf(InstalledApp("com.example.uno", "Uno"), InstalledApp("com.zhiliaoapp.musically", "TikTok"))

        store.completeOnboarding(Preset.STRICT, selected, scrollEnabled = true)

        val config = store.config.first()
        assertThat(config.onboardingDone).isTrue()
        assertThat(config.settings.preset).isEqualTo(Preset.STRICT)
        assertThat(config.settings.scroll).isEqualTo(ScrollClosure(enabled = true))
        assertThat(config.settings.leisurePackages).containsExactly("com.example.uno", "com.zhiliaoapp.musically").inOrder()
        val uno = config.appConfigs.single { it.packageName == "com.example.uno" }
        assertThat(uno.label).isEqualTo("Uno")
        assertThat(uno.enabled).isTrue()
        assertThat(uno.pauseEnabled).isTrue()
        assertThat(uno.blockMode).isEqualTo(com.raul.lockin.core.model.config.BlockMode.WHOLE_APP)
        val tiktok = config.appConfigs.single { it.packageName == "com.zhiliaoapp.musically" }
        assertThat(tiktok.enabled).isTrue()
        assertThat(tiktok.pauseEnabled).isTrue()
        val other = config.appConfigs.single { it.packageName == "com.instagram.android" }
        assertThat(other.enabled).isFalse()
    }

    @Test
    fun `las elegidas en la bienvenida paran al abrirse tambien Instagram y YouTube`() = runTest {
        val packages = listOf("com.instagram.android", "com.google.android.youtube", "com.example.uno")

        store.completeOnboarding(Preset.BALANCED, packages.map { InstalledApp(it, it) }, scrollEnabled = false)

        val chosen = store.config.first().appConfigs.filter { it.packageName in packages }
        assertThat(chosen).hasSize(3)
        assertThat(chosen.filterNot { it.fallbackBlockWholeApp }).isEmpty()
    }

    @Test
    fun `completing onboarding without apps leaves leisure empty and scroll off`() = runTest {
        store.completeOnboarding(Preset.BALANCED)

        val settings = store.config.first().settings
        assertThat(settings.leisurePackages).isEmpty()
        assertThat(settings.scroll).isEqualTo(ScrollClosure())
        assertThat(store.config.first().appConfigs.filter { it.enabled }).isEmpty()
    }
}
