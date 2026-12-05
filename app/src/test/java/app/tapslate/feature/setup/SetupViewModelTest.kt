package app.tapslate.feature.setup

import app.tapslate.fakes.FakeLanguagePackRepository
import app.tapslate.fakes.FakeSettingsStore
import app.tapslate.settings.Provider
import app.tapslate.settings.ScreenScript
import app.tapslate.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        store: FakeSettingsStore = FakeSettingsStore(),
        packs: FakeLanguagePackRepository = FakeLanguagePackRepository(),
    ) = SetupViewModel(store, packs, MutableStateFlow(false))

    @Test
    fun loadsSavedSettings() = runTest(dispatcher) {
        val store = FakeSettingsStore(Settings(provider = Provider.ANTHROPIC, model = "m", targetLanguage = "French"))
        store.keys[Provider.ANTHROPIC] = "k"
        val vm = viewModel(store)
        advanceUntilIdle()

        val s = vm.state.value
        assertTrue(s.loaded)
        assertEquals(Provider.ANTHROPIC, s.provider)
        assertEquals("m", s.model)
        assertEquals("French", s.targetLanguage)
        assertTrue(s.hasSavedKey)
    }

    @Test
    fun providerSwitchResetsModelBaseUrlAndKeyInput() = runTest(dispatcher) {
        val store = FakeSettingsStore(Settings(provider = Provider.GEMINI, model = "custom"))
        store.keys[Provider.GEMINI] = "k"
        val vm = viewModel(store)
        advanceUntilIdle()
        vm.onApiKeyChanged("typed")

        vm.onProviderSelected(Provider.OPENAI_COMPATIBLE)
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(Provider.OPENAI_COMPATIBLE, s.provider)
        assertEquals(Provider.OPENAI_COMPATIBLE.defaultModel, s.model)
        assertEquals(Provider.OPENAI_COMPATIBLE.defaultBaseUrl, s.baseUrl)
        assertEquals("", s.apiKeyInput)
        assertFalse(s.hasSavedKey)
    }

    @Test
    fun offlineSourceSetsScreenScript() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()

        vm.onOfflineSourceChanged("ja")
        assertEquals(ScreenScript.JAPANESE, vm.state.value.screenScript)
        assertEquals("ja", vm.state.value.offline.source)

        vm.onOfflineSourceChanged(Settings.AUTO_DETECT)
        assertEquals(ScreenScript.JAPANESE, vm.state.value.screenScript)
    }

    @Test
    fun downloadFailureIsTyped() = runTest(dispatcher) {
        val packs = FakeLanguagePackRepository().apply { downloadError = IOException("no network") }
        val vm = viewModel(packs = packs)
        advanceUntilIdle()

        vm.onDownloadPack("fr")
        assertEquals(setOf("fr"), vm.state.value.offline.downloading)
        advanceUntilIdle()

        val offline = vm.state.value.offline
        assertEquals(OfflineError.DownloadFailed("fr", "no network"), offline.error)
        assertTrue(offline.downloading.isEmpty())
    }

    @Test
    fun downloadSuccessRefreshesPacks() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()

        vm.onDownloadPack("fr")
        advanceUntilIdle()

        assertEquals(setOf("en", "fr"), vm.state.value.offline.downloaded)
    }

    @Test
    fun packCheckFailureIsTyped() = runTest(dispatcher) {
        val packs = FakeLanguagePackRepository().apply { listError = IllegalStateException("no play services") }
        val vm = viewModel(FakeSettingsStore(Settings(provider = Provider.OFFLINE)), packs)
        advanceUntilIdle()

        assertEquals(OfflineError.PacksCheckFailed("no play services"), vm.state.value.offline.error)
        assertEquals(StartBlocker.LanguagePack("en"), vm.state.value.copy(overlayGranted = true).startBlocker)
    }

    @Test
    fun saveStoresKeyAndFlipsHasSavedKey() = runTest(dispatcher) {
        val store = FakeSettingsStore()
        val vm = viewModel(store)
        advanceUntilIdle()
        vm.onModelChanged("gemini-pro")
        vm.onApiKeyChanged("secret")

        vm.save()
        advanceUntilIdle()

        assertEquals("secret", store.keys[Provider.GEMINI])
        assertEquals("gemini-pro", store.current.model)
        val s = vm.state.value
        assertEquals("", s.apiKeyInput)
        assertTrue(s.hasSavedKey)
        assertTrue(s.savedMessageVisible)
    }

    @Test
    fun saveThenCallsBackAfterSaving() = runTest(dispatcher) {
        val store = FakeSettingsStore()
        val vm = viewModel(store)
        advanceUntilIdle()
        vm.onTargetLanguageChanged("German")

        var savedLanguage: String? = null
        vm.saveThen { savedLanguage = store.current.targetLanguage }
        advanceUntilIdle()

        assertEquals("German", savedLanguage)
        assertFalse(vm.state.value.savedMessageVisible)
    }
}
