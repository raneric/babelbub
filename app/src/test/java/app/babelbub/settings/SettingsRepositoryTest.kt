package app.babelbub.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import app.babelbub.fakes.FakeLanguagePackRepository
import app.babelbub.fakes.FakeProvider
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.cloud.gemini.GeminiProvider
import app.babelbub.provider.cloud.openai.OpenAiCompatibleProvider
import app.babelbub.provider.offline.OfflineEngines
import app.babelbub.provider.offline.OfflineProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Reversible, so tests can check that keys go through the cipher. */
    private object ReversingCipher : KeyCipher {
        override fun encrypt(plain: String) = plain.reversed()
        override fun decrypt(blob: String) = blob.reversed()
    }

    private fun TestScope.dataStore(file: File = File(tmp.root, "settings.preferences_pb")) =
        PreferenceDataStoreFactory.create(
            migrations = listOf(FlatSettingsMigration, RetiredDefaultsMigration),
            scope = backgroundScope,
            produceFile = { file },
        )

    @Test
    fun freshInstallUsesDefaults() = runTest(UnconfinedTestDispatcher()) {
        val repo = SettingsRepository(dataStore(), ReversingCipher)
        assertEquals(AppSettings(), repo.appSettings.first())
        val gemini = GeminiProvider()
        assertEquals(gemini.defaultConfig, repo.providerConfig(gemini).first())
    }

    @Test
    fun priceSettingsRoundTrip() = runTest(UnconfinedTestDispatcher()) {
        val repo = SettingsRepository(dataStore(), ReversingCipher)
        assertEquals(PriceSettings(), repo.priceSettings.first())

        repo.savePriceSettings(PriceSettings(enabled = true, currency = "MGA"))
        assertEquals(PriceSettings(enabled = true, currency = "MGA"), repo.priceSettings.first())

        repo.savePriceSettings(PriceSettings(enabled = false, currency = ""))
        assertEquals(PriceSettings(), repo.priceSettings.first())
    }

    @Test
    fun roundTrip() = runTest(UnconfinedTestDispatcher()) {
        val repo = SettingsRepository(dataStore(), ReversingCipher)
        val openAi = OpenAiCompatibleProvider()
        val offline = OfflineProvider(FakeLanguagePackRepository(), OfflineEngines())

        repo.saveAppSettings(AppSettings("OPENAI_COMPATIBLE", ScreenScript.KOREAN))
        repo.saveProviderConfig(openAi, openAi.defaultConfig.with("model", "  llama3 "))
        repo.saveProviderConfig(offline, offline.defaultConfig.with(OfflineProvider.WIFI_ONLY, "false"))
        repo.saveApiKey(openAi.id, " sk-1 ")

        assertEquals(AppSettings("OPENAI_COMPATIBLE", ScreenScript.KOREAN), repo.appSettings.first())
        assertEquals("llama3", repo.providerConfig(openAi).first()["model"])
        assertFalse(OfflineProvider.wifiOnly(repo.providerConfig(offline).first()))
        assertTrue(repo.hasApiKey(openAi.id))
        assertEquals("sk-1", repo.apiKey(openAi.id))
        assertFalse(repo.hasApiKey("GEMINI"))

        repo.clearApiKey(openAi.id)
        assertNull(repo.apiKey(openAi.id))
    }

    @Test
    fun eachProviderKeepsItsOwnModel() = runTest(UnconfinedTestDispatcher()) {
        val repo = SettingsRepository(dataStore(), ReversingCipher)
        val gemini = GeminiProvider()
        val openAi = OpenAiCompatibleProvider()

        repo.saveProviderConfig(gemini, ProviderConfig(mapOf("model" to "gemini-2.5-pro")))
        repo.saveProviderConfig(openAi, ProviderConfig(mapOf("model" to "gpt-5")))

        assertEquals("gemini-2.5-pro", repo.providerConfig(gemini).first()["model"])
        assertEquals("gpt-5", repo.providerConfig(openAi).first()["model"])
        // Unsaved keys still fall back to the provider's defaults.
        assertEquals(gemini.defaultConfig["baseUrl"], repo.providerConfig(gemini).first()["baseUrl"])
    }

    @Test
    fun defaultsAreNotStoredSoANewDefaultReachesTheUser() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tmp.root, "defaults.preferences_pb")
        val store = dataStore(file)
        val repo = SettingsRepository(store, ReversingCipher)
        val gemini = GeminiProvider()

        repo.saveProviderConfig(gemini, gemini.defaultConfig.with("targetLanguage", "German"))
        val stored = store.data.first().asMap().keys.map { it.name }.filter { it.startsWith("provider.") }
        assertEquals(listOf("provider.GEMINI.targetLanguage"), stored)

        // Going back to the default removes the stored value.
        repo.saveProviderConfig(gemini, ProviderConfig(mapOf("model" to "gemini-2.5-pro")))
        repo.saveProviderConfig(gemini, gemini.defaultConfig)
        assertEquals(gemini.defaultConfig, repo.providerConfig(gemini).first())
    }

    @Test
    fun upgradeReplacesRetiredDefaultModels() = runTest(UnconfinedTestDispatcher()) {
        // Plays a version 2 install that saved the old defaults.
        val previousBuild = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = currentData.asMap().isEmpty()
            override suspend fun migrate(currentData: Preferences): Preferences = mutablePreferencesOf(
                intPreferencesKey("settings_version") to 2,
                stringPreferencesKey("provider.GEMINI.model") to "gemini-2.5-flash",
                stringPreferencesKey("provider.GEMINI.targetLanguage") to "French",
                stringPreferencesKey("provider.OPENAI_COMPATIBLE.model") to "gpt-4o-mini",
            )
            override suspend fun cleanUp() = Unit
        }
        val store = PreferenceDataStoreFactory.create(
            migrations = listOf(previousBuild, FlatSettingsMigration, RetiredDefaultsMigration),
            scope = backgroundScope,
            produceFile = { File(tmp.root, "retired.preferences_pb") },
        )
        val repo = SettingsRepository(store, ReversingCipher)
        val gemini = GeminiProvider()
        val openAi = OpenAiCompatibleProvider()

        assertEquals(gemini.defaultConfig["model"], repo.providerConfig(gemini).first()["model"])
        assertEquals("French", repo.providerConfig(gemini).first()["targetLanguage"])
        assertEquals(openAi.defaultConfig["model"], repo.providerConfig(openAi).first()["model"])

        // Runs once: choosing the old model again afterwards sticks.
        repo.saveProviderConfig(gemini, ProviderConfig(mapOf("model" to "gemini-2.5-flash")))
        assertEquals("gemini-2.5-flash", repo.providerConfig(gemini).first()["model"])
    }

    @Test
    fun aNewProviderNeedsNoStoreChanges() = runTest(UnconfinedTestDispatcher()) {
        val repo = SettingsRepository(dataStore(), ReversingCipher)
        val fake = FakeProvider()
        repo.saveProviderConfig(fake, ProviderConfig(mapOf("model" to "fake-2", "extra" to "x")))
        assertEquals(ProviderConfig(mapOf("model" to "fake-2", "extra" to "x")), repo.providerConfig(fake).first())
    }

    @Test
    fun upgradeKeepsEverything() = runTest(UnconfinedTestDispatcher()) {
        // Plays the previous build: puts the old flat layout in the file before our migration runs.
        val previousBuild = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = currentData.asMap().isEmpty()
            override suspend fun migrate(currentData: Preferences): Preferences = mutablePreferencesOf(
                stringPreferencesKey("provider") to "OPENAI_COMPATIBLE",
                stringPreferencesKey("model") to "mistral-small",
                stringPreferencesKey("base_url") to "https://api.mistral.ai/v1",
                stringPreferencesKey("target_language") to "French",
                stringPreferencesKey("offline_target_language") to "de",
                booleanPreferencesKey("offline_wifi_only") to false,
                stringPreferencesKey("screen_script") to "CHINESE",
                stringPreferencesKey("api_key_OPENAI_COMPATIBLE") to ReversingCipher.encrypt("sk-old"),
            )
            override suspend fun cleanUp() = Unit
        }
        val store = PreferenceDataStoreFactory.create(
            migrations = listOf(previousBuild, FlatSettingsMigration, RetiredDefaultsMigration),
            scope = backgroundScope,
            produceFile = { File(tmp.root, "upgrade.preferences_pb") },
        )
        val repo = SettingsRepository(store, ReversingCipher)
        val openAi = OpenAiCompatibleProvider()
        val offline = OfflineProvider(FakeLanguagePackRepository(), OfflineEngines())

        assertEquals(AppSettings("OPENAI_COMPATIBLE", ScreenScript.CHINESE), repo.appSettings.first())
        val openAiConfig = repo.providerConfig(openAi).first()
        assertEquals("mistral-small", openAiConfig["model"])
        assertEquals("https://api.mistral.ai/v1", openAiConfig["baseUrl"])
        assertEquals("French", openAiConfig["targetLanguage"])
        assertEquals("French", repo.providerConfig(GeminiProvider()).first()["targetLanguage"])
        val offlineConfig = repo.providerConfig(offline).first()
        assertEquals(OfflineProvider.AUTO_DETECT, offlineConfig[OfflineProvider.SOURCE])
        assertEquals("de", offlineConfig[OfflineProvider.TARGET])
        assertFalse(OfflineProvider.wifiOnly(offlineConfig))
        assertEquals("sk-old", repo.apiKey("OPENAI_COMPATIBLE"))
    }
}
