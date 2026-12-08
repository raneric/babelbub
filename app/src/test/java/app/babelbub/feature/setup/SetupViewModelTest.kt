package app.babelbub.feature.setup

import app.babelbub.fakes.FakeLanguagePackRepository
import app.babelbub.fakes.FakeProvider
import app.babelbub.fakes.FakeSettingsStore
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ProviderRegistry
import app.babelbub.provider.Requirement
import app.babelbub.provider.cloud.LlmProvider
import app.babelbub.provider.cloud.anthropic.AnthropicProvider
import app.babelbub.provider.cloud.gemini.GeminiProvider
import app.babelbub.provider.cloud.openai.OpenAiCompatibleProvider
import app.babelbub.provider.offline.OfflineError
import app.babelbub.provider.offline.OfflineEngines
import app.babelbub.provider.offline.OfflineProvider
import app.babelbub.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val packs = FakeLanguagePackRepository()
    private val registry = ProviderRegistry(
        listOf(
            GeminiProvider(),
            OpenAiCompatibleProvider(),
            AnthropicProvider(),
            OfflineProvider(packs, OfflineEngines()),
        ),
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        store: FakeSettingsStore = FakeSettingsStore(),
        registry: ProviderRegistry = this@SetupViewModelTest.registry,
    ) = SetupViewModel(store, registry, packs, MutableStateFlow(false)).also {
        it.onOverlayPermissionChanged(true)
        advanceUntilIdle()
    }

    @Test
    fun loadsSavedSettings() = runTest(dispatcher) {
        val store = FakeSettingsStore(
            AppSettings(providerId = "ANTHROPIC"),
            mutableMapOf("ANTHROPIC" to mapOf("model" to "m", "targetLanguage" to "French")),
        )
        store.keys["ANTHROPIC"] = "k"
        val vm = viewModel(store)

        val s = vm.state.value
        assertTrue(s.loaded)
        assertEquals("ANTHROPIC", s.providerId)
        assertEquals("m", s.providerConfig[LlmProvider.MODEL])
        assertEquals("French", s.providerConfig[LlmProvider.TARGET_LANGUAGE])
        assertEquals("https://api.anthropic.com/v1", s.providerConfig[LlmProvider.BASE_URL])
        assertTrue(s.hasSavedKey)
        assertTrue(s.canStart)
    }

    @Test
    fun unknownSavedProviderFallsBackToFirst() = runTest(dispatcher) {
        val vm = viewModel(FakeSettingsStore(AppSettings(providerId = "REMOVED")))
        assertEquals("GEMINI", vm.state.value.providerId)
    }

    @Test
    fun providerSwitchShowsThatProvidersConfigAndForgetsKeyInput() = runTest(dispatcher) {
        val store = FakeSettingsStore(
            AppSettings(providerId = "GEMINI"),
            mutableMapOf("OPENAI_COMPATIBLE" to mapOf("model" to "mistral-small", "baseUrl" to "https://api.mistral.ai/v1")),
        )
        store.keys["GEMINI"] = "k"
        val vm = viewModel(store)
        vm.onApiKeyChanged("typed")

        vm.onProviderSelected("OPENAI_COMPATIBLE")
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals("OPENAI_COMPATIBLE", s.providerId)
        assertEquals("mistral-small", s.providerConfig[LlmProvider.MODEL])
        assertEquals("https://api.mistral.ai/v1", s.providerConfig[LlmProvider.BASE_URL])
        assertEquals("English", s.providerConfig[LlmProvider.TARGET_LANGUAGE])
        assertEquals("", s.apiKeyInput)
        assertFalse(s.hasSavedKey)
        assertEquals(StartBlocker.Provider(Requirement.ApiKey), s.startBlocker)
    }

    @Test
    fun switchingBackKeepsUnsavedEdits() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onConfigChanged(vm.state.value.providerConfig.with(LlmProvider.MODEL, "gemini-2.5-pro"))

        vm.onProviderSelected("ANTHROPIC")
        assertEquals("claude-haiku-5-5", vm.state.value.providerConfig[LlmProvider.MODEL])
        vm.onProviderSelected("GEMINI")

        assertEquals("gemini-2.5-pro", vm.state.value.providerConfig[LlmProvider.MODEL])
    }

    @Test
    fun switchingToOfflineKeepsSavedOfflineLanguages() = runTest(dispatcher) {
        val vm = viewModel(FakeSettingsStore(configs = mutableMapOf("OFFLINE" to mapOf("source" to "fr"))))

        vm.onProviderSelected("OFFLINE")
        advanceUntilIdle()

        assertEquals("fr", vm.state.value.providerConfig[OfflineProvider.SOURCE])
        assertEquals(StartBlocker.Provider(Requirement.LanguagePack("fr")), vm.state.value.startBlocker)
    }

    @Test
    fun offlineSourceSetsScreenScript() = runTest(dispatcher) {
        val vm = viewModel(FakeSettingsStore(AppSettings(providerId = "OFFLINE")))
        val config = vm.state.value.providerConfig

        vm.onConfigChanged(config.with(OfflineProvider.SOURCE, "ja"))
        assertEquals(ScreenScript.JAPANESE, vm.state.value.screenScript)

        vm.onConfigChanged(config.with(OfflineProvider.SOURCE, OfflineProvider.AUTO_DETECT))
        assertEquals(ScreenScript.JAPANESE, vm.state.value.screenScript)
    }

    @Test
    fun readinessFollowsConfigAndKey() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(StartBlocker.Provider(Requirement.ApiKey), vm.state.value.startBlocker)

        vm.onApiKeyChanged("sk")
        advanceUntilIdle()
        assertNull(vm.state.value.startBlocker)

        vm.onConfigChanged(vm.state.value.providerConfig.with(LlmProvider.MODEL, ""))
        advanceUntilIdle()
        assertEquals(StartBlocker.Provider(Requirement.Model), vm.state.value.startBlocker)
    }

    @Test
    fun downloadFailureIsTyped() = runTest(dispatcher) {
        packs.downloadError = IOException("no network")
        val vm = viewModel()

        vm.onDownloadPack("fr", wifiOnly = true)
        assertEquals(setOf("fr"), vm.state.value.languagePacks.downloading)
        advanceUntilIdle()

        val state = vm.state.value.languagePacks
        assertEquals(OfflineError.DownloadFailed("fr", "no network"), state.error)
        assertTrue(state.downloading.isEmpty())
    }

    @Test
    fun downloadSuccessRefreshesPacksAndReadiness() = runTest(dispatcher) {
        val vm = viewModel(FakeSettingsStore(
                AppSettings(providerId = "OFFLINE"),
                mutableMapOf("OFFLINE" to mapOf("source" to "fr")),
            ))
        assertEquals(StartBlocker.Provider(Requirement.LanguagePack("fr")), vm.state.value.startBlocker)

        vm.onDownloadPack("fr", wifiOnly = false)
        advanceUntilIdle()

        assertEquals(setOf("en", "fr"), vm.state.value.languagePacks.downloaded)
        assertNull(vm.state.value.startBlocker)
    }

    @Test
    fun packCheckFailureIsTyped() = runTest(dispatcher) {
        packs.listError = IllegalStateException("no play services")
        val vm = viewModel(FakeSettingsStore(AppSettings(providerId = "OFFLINE")))

        assertEquals(OfflineError.PacksCheckFailed("no play services"), vm.state.value.languagePacks.error)
        assertEquals(StartBlocker.Provider(Requirement.LanguagePack("en")), vm.state.value.startBlocker)
    }

    @Test
    fun saveStoresKeyAndFlipsHasSavedKey() = runTest(dispatcher) {
        val store = FakeSettingsStore()
        val vm = viewModel(store)
        vm.onConfigChanged(vm.state.value.providerConfig.with(LlmProvider.MODEL, "gemini-pro"))
        vm.onApiKeyChanged("secret")

        vm.save()
        advanceUntilIdle()

        assertEquals("secret", store.keys["GEMINI"])
        assertEquals("GEMINI", store.current.providerId)
        assertEquals("gemini-pro", store.configs.getValue("GEMINI")["model"])
        val s = vm.state.value
        assertEquals("", s.apiKeyInput)
        assertTrue(s.hasSavedKey)
        assertTrue(s.savedMessageVisible)
    }

    @Test
    fun saveNormalizesTheProvidersConfig() = runTest(dispatcher) {
        val store = FakeSettingsStore(AppSettings(providerId = "OPENAI_COMPATIBLE"))
        val vm = viewModel(store)
        vm.onConfigChanged(vm.state.value.providerConfig.with(LlmProvider.BASE_URL, "http://localhost:11434/v1/"))

        vm.save()
        advanceUntilIdle()

        assertEquals("http://localhost:11434/v1", store.configs.getValue("OPENAI_COMPATIBLE")["baseUrl"])
    }

    @Test
    fun saveThenCallsBackAfterSaving() = runTest(dispatcher) {
        val store = FakeSettingsStore()
        val vm = viewModel(store)
        vm.onConfigChanged(vm.state.value.providerConfig.with(LlmProvider.TARGET_LANGUAGE, "German"))

        var savedLanguage: String? = null
        vm.saveThen { savedLanguage = store.configs["GEMINI"]?.get("targetLanguage") }
        advanceUntilIdle()

        assertEquals("German", savedLanguage)
        assertFalse(vm.state.value.savedMessageVisible)
    }

    @Test
    fun aNewProviderWorksWithoutOtherChanges() = runTest(dispatcher) {
        val fake = FakeProvider(needsApiKey = false)
        val vm = viewModel(registry = ProviderRegistry(registry.all + fake))
        assertTrue(fake in vm.providers)

        vm.onProviderSelected(fake.id)
        advanceUntilIdle()

        assertEquals("fake-1", vm.state.value.providerConfig["model"])
        assertTrue(vm.state.value.canStart)
    }

    @Test
    fun clearCacheClearsAndConfirms() = runTest {
        var cleared = 0
        val vm = SetupViewModel(FakeSettingsStore(), registry, packs, MutableStateFlow(false)) { cleared++ }
        advanceUntilIdle()
        assertFalse(vm.state.value.cacheClearedMessageVisible)

        vm.clearCache()

        assertEquals(1, cleared)
        assertTrue(vm.state.value.cacheClearedMessageVisible)
    }

    @Test
    fun pricesAreSavedAtOnceAndFetchRatesWhenTurnedOn() = runTest(dispatcher) {
        val store = FakeSettingsStore()
        var refreshes = 0
        val vm = SetupViewModel(
            store, registry, packs, MutableStateFlow(false),
            refreshRates = { refreshes++ },
            locale = java.util.Locale.FRANCE,
        )
        advanceUntilIdle()
        assertFalse(vm.state.value.prices.enabled)
        assertEquals("EUR", vm.state.value.priceCurrency)

        vm.onPricesEnabledChanged(true)
        vm.onPriceCurrencySelected("MGA")
        advanceUntilIdle()

        assertEquals(app.babelbub.settings.PriceSettings(enabled = true, currency = "MGA"), store.prices.value)
        assertEquals("MGA", vm.state.value.priceCurrency)
        assertEquals(2, refreshes)
    }

    @Test
    fun savedPricesAreLoaded() = runTest(dispatcher) {
        val store = FakeSettingsStore()
        store.prices.value = app.babelbub.settings.PriceSettings(enabled = true, currency = "MGA")
        val vm = viewModel(store)
        assertTrue(vm.state.value.prices.enabled)
        assertEquals("MGA", vm.state.value.priceCurrency)
    }
}
