package app.babelbub.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.ProviderRegistry
import app.babelbub.provider.TranslationProvider
import app.babelbub.provider.offline.LanguagePackRepository
import app.babelbub.provider.offline.LanguagePackState
import app.babelbub.provider.offline.OfflineError
import app.babelbub.settings.AppSettings
import app.babelbub.settings.PriceSettings
import app.babelbub.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Owns the setup screen's state: loads and saves settings, the API key and the offline
 * language packs, and asks the selected provider whether Start is allowed. Survives rotation.
 * Knows no provider in particular: everything provider-specific goes through [registry].
 *
 * Built by [SetupViewModelFactory] from the app's [app.babelbub.core.AppContainer].
 *
 * @param running whether the bubble is on, e.g. `OverlayService.running`
 * @param refreshRates downloads exchange rates if needed, e.g. `AppContainer.refreshRatesIfEnabled`
 * @param locale picks the default currency for "Prices"
 * @param clearTranslationCache forgets remembered translations, e.g. `TranslationCache::clear`
 */
class SetupViewModel(
    private val settings: SettingsStore,
    private val registry: ProviderRegistry,
    private val packs: LanguagePackRepository,
    running: StateFlow<Boolean>,
    private val refreshRates: suspend () -> Unit = {},
    private val locale: Locale = Locale.getDefault(),
    private val clearTranslationCache: () -> Unit = {},
) : ViewModel() {

    // Intents update this synchronously, so text fields never see a stale value.
    private val ui = MutableStateFlow(SetupUiState(running = running.value))

    val state: StateFlow<SetupUiState> = ui.asStateFlow()

    /** Chip order on screen. */
    val providers: List<TranslationProvider> get() = registry.all

    /**
     * Each provider's config as edited on screen, so switching chips back and forth keeps
     * unsaved edits for every provider. Starts from what each provider saved.
     */
    private val configs = mutableMapOf<String, ProviderConfig>()

    private val provider: TranslationProvider get() = registry.byId(ui.value.providerId)

    init {
        viewModelScope.launch {
            running.collect { r -> ui.update { it.copy(running = r) } }
        }
        viewModelScope.launch {
            val saved = settings.appSettings.first()
            val prices = settings.priceSettings.first()
            registry.all.forEach { configs[it.id] = settings.providerConfig(it).first() }
            val provider = registry.byId(saved.providerId)
            val config = configs.getValue(provider.id)
            val hasKey = settings.hasApiKey(provider.id)
            val requirement = provider.missingRequirement(config, hasKey)
            ui.update {
                it.copy(
                    loaded = true,
                    providerId = provider.id,
                    providerConfig = config,
                    hasSavedKey = hasKey,
                    screenScript = saved.screenScript,
                    providerRequirement = requirement,
                    prices = prices,
                    priceCurrency = prices.targetCurrency(locale),
                )
            }
            refreshPacks()
            watchReadiness()
        }
    }

    /** Re-asks the provider what it needs whenever something it depends on changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun watchReadiness() {
        viewModelScope.launch {
            ui.map { ReadinessInputs(it.providerId, it.providerConfig, it.hasApiKey, it.languagePacks.downloaded) }
                .distinctUntilChanged()
                .mapLatest { inputs ->
                    inputs to registry.byId(inputs.providerId).missingRequirement(inputs.config, inputs.hasApiKey)
                }
                // Drop results computed for inputs that changed meanwhile.
                .filter { (inputs, _) -> inputs.providerId == ui.value.providerId && inputs.config == ui.value.providerConfig }
                .collect { (_, requirement) -> ui.update { it.copy(providerRequirement = requirement) } }
        }
    }

    private data class ReadinessInputs(
        val providerId: String,
        val config: ProviderConfig,
        val hasApiKey: Boolean,
        val downloadedPacks: Set<String>,
    )

    fun onOverlayPermissionChanged(granted: Boolean) = ui.update { it.copy(overlayGranted = granted) }

    /** Shows [id]'s own config (saved, or as edited earlier on screen); the typed key is forgotten. */
    fun onProviderSelected(id: String) {
        if (ui.value.providerId == id) return
        val provider = registry.byId(id)
        ui.update {
            it.copy(
                providerId = provider.id,
                providerConfig = configs[provider.id] ?: provider.defaultConfig,
                apiKeyInput = "",
            )
        }
        if (!ui.value.loaded) return
        viewModelScope.launch {
            val hasKey = settings.hasApiKey(provider.id)
            ui.update { if (it.providerId == provider.id) it.copy(hasSavedKey = hasKey) else it }
            refreshPacks()
        }
    }

    fun onConfigChanged(config: ProviderConfig) {
        val provider = provider
        val old = ui.value.providerConfig
        configs[provider.id] = config
        val script = provider.screenScriptAfterChange(old, config)
        ui.update { it.copy(providerConfig = config, screenScript = script ?: it.screenScript) }
    }

    fun onApiKeyChanged(value: String) = ui.update { it.copy(apiKeyInput = value) }
    fun onScreenScriptSelected(script: ScreenScript) = ui.update { it.copy(screenScript = script) }

    fun onDownloadPack(code: String, wifiOnly: Boolean) {
        if (code in ui.value.languagePacks.downloading) return
        updatePacks { copy(error = null, downloading = downloading + code) }
        viewModelScope.launch {
            try {
                packs.download(code, wifiOnly)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updatePacks { copy(error = OfflineError.DownloadFailed(code, e.message ?: "")) }
            } finally {
                updatePacks { copy(downloading = downloading - code) }
            }
            refreshPacks()
        }
    }

    fun onDeletePack(code: String) {
        updatePacks { copy(error = null) }
        viewModelScope.launch {
            try {
                packs.delete(code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updatePacks { copy(error = e.message?.let { OfflineError.Other(it) }) }
            }
            refreshPacks()
        }
    }

    /** The "Prices" switch. Saved at once; turning it on downloads exchange rates in the background. */
    fun onPricesEnabledChanged(enabled: Boolean) = savePrices(ui.value.prices.copy(enabled = enabled))

    /** A currency picked under "Prices", e.g. "MGA". Saved at once. */
    fun onPriceCurrencySelected(code: String) = savePrices(ui.value.prices.copy(currency = code))

    private fun savePrices(prices: PriceSettings) {
        ui.update { it.copy(prices = prices, priceCurrency = prices.targetCurrency(locale)) }
        viewModelScope.launch {
            settings.savePriceSettings(prices)
            if (prices.enabled) {
                try {
                    refreshRates()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The bubble tries again; a tap says when rates are still missing.
                }
            }
        }
    }

    /** The "Clear translation cache" button: the next tap translates everything afresh. */
    fun clearCache() {
        clearTranslationCache()
        ui.update { it.copy(cacheClearedMessageVisible = true) }
    }

    /** The Save button: persists everything and shows "Saved". */
    fun save() {
        viewModelScope.launch {
            saveAll()
            ui.update { it.copy(savedMessageVisible = true) }
        }
    }

    /**
     * The Start button: saves first so the bubble uses what is on screen, not the last
     * saved settings, then calls [onSaved].
     */
    fun saveThen(onSaved: () -> Unit) {
        viewModelScope.launch {
            saveAll()
            onSaved()
        }
    }

    private suspend fun saveAll() {
        val s = ui.value
        val provider = provider
        settings.saveAppSettings(AppSettings(providerId = provider.id, screenScript = s.screenScript))
        settings.saveProviderConfig(provider, provider.normalize(s.providerConfig))
        if (provider.needsApiKey && s.apiKeyInput.isNotBlank()) {
            settings.saveApiKey(provider.id, s.apiKeyInput)
            ui.update { it.copy(apiKeyInput = "", hasSavedKey = true) }
        }
    }

    /**
     * Re-reads the packs on the phone; on failure says why instead of silently disabling Start.
     * Done for every provider: it's cheap, and the result only shows in the offline settings.
     */
    private suspend fun refreshPacks() {
        try {
            val downloaded = packs.downloaded()
            updatePacks { copy(downloaded = downloaded) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updatePacks {
                copy(
                    downloaded = emptySet(),
                    error = OfflineError.PacksCheckFailed(e.message ?: e.javaClass.simpleName),
                )
            }
        }
    }

    private fun updatePacks(change: LanguagePackState.() -> LanguagePackState) =
        ui.update { it.copy(languagePacks = it.languagePacks.change()) }
}
