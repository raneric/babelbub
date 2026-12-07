package app.babelbub.fakes

import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.TranslationProvider
import app.babelbub.settings.AppSettings
import app.babelbub.settings.PriceSettings
import app.babelbub.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory settings; API keys are stored in plain text. */
class FakeSettingsStore(
    initial: AppSettings = AppSettings(),
    /** Saved config values per provider id. */
    val configs: MutableMap<String, Map<String, String>> = mutableMapOf(),
) : SettingsStore {
    private val app = MutableStateFlow(initial)
    private val configChanges = MutableStateFlow(0)
    val keys = mutableMapOf<String, String>()

    val current: AppSettings get() = app.value

    override val appSettings: Flow<AppSettings> = app

    override suspend fun saveAppSettings(settings: AppSettings) {
        app.value = settings
    }

    val prices = MutableStateFlow(PriceSettings())
    override val priceSettings: Flow<PriceSettings> = prices

    override suspend fun savePriceSettings(settings: PriceSettings) {
        prices.value = settings
    }

    override fun providerConfig(provider: TranslationProvider): Flow<ProviderConfig> = configChanges.map {
        ProviderConfig(provider.defaultConfig.values + configs[provider.id].orEmpty())
    }

    override suspend fun saveProviderConfig(provider: TranslationProvider, config: ProviderConfig) {
        configs[provider.id] = configs[provider.id].orEmpty() + config.values
        configChanges.value++
    }

    override suspend fun saveApiKey(providerId: String, key: String) {
        keys[providerId] = key
    }

    override suspend fun hasApiKey(providerId: String) = providerId in keys
    override suspend fun apiKey(providerId: String) = keys[providerId]
    override suspend fun clearApiKey(providerId: String) {
        keys -= providerId
    }
}
