package app.babelbub.settings

import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.TranslationProvider
import kotlinx.coroutines.flow.Flow

/**
 * Saved settings and encrypted API keys. Knows no provider in particular: adding a
 * provider needs no change here. An interface so screens can be tested with a fake.
 */
interface SettingsStore {
    val appSettings: Flow<AppSettings>
    suspend fun saveAppSettings(settings: AppSettings)

    /** "Prices": saved as soon as they change on screen, separately from the provider settings. */
    val priceSettings: Flow<PriceSettings>
    suspend fun savePriceSettings(settings: PriceSettings)

    /** [provider]'s saved config; each unsaved key falls back to [TranslationProvider.defaultConfig]. */
    fun providerConfig(provider: TranslationProvider): Flow<ProviderConfig>
    /**
     * Values equal to [provider]'s default aren't stored (a stored one is removed), so a
     * later change of default reaches users who never changed that value.
     */
    suspend fun saveProviderConfig(provider: TranslationProvider, config: ProviderConfig)

    suspend fun hasApiKey(providerId: String): Boolean
    suspend fun apiKey(providerId: String): String?
    suspend fun saveApiKey(providerId: String, key: String)
    suspend fun clearApiKey(providerId: String)
}
