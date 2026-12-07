package app.babelbub.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.TranslationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** The app's settings file. Older layouts are migrated, in order, the first time it's read. */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    produceMigrations = { listOf(FlatSettingsMigration, RetiredDefaultsMigration) },
)

/**
 * [SettingsStore] backed by DataStore. Each provider's config is stored under
 * `provider.<id>.<key>`; API keys are encrypted with [cipher].
 */
class SettingsRepository(
    private val store: DataStore<Preferences>,
    private val cipher: KeyCipher = KeyVault,
) : SettingsStore {

    override val appSettings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            providerId = prefs[SettingsKeys.PROVIDER].orEmpty(),
            screenScript = prefs[SettingsKeys.SCREEN_SCRIPT]
                ?.let { runCatching { ScreenScript.valueOf(it) }.getOrNull() }
                ?: ScreenScript.LATIN,
        )
    }

    override suspend fun saveAppSettings(settings: AppSettings) {
        store.edit { prefs ->
            prefs[SettingsKeys.PROVIDER] = settings.providerId
            prefs[SettingsKeys.SCREEN_SCRIPT] = settings.screenScript.name
            // Written settings are in the current layout: never migrate them.
            prefs[SettingsKeys.VERSION] = SettingsKeys.CURRENT_VERSION
        }
    }

    override val priceSettings: Flow<PriceSettings> = store.data.map { prefs ->
        PriceSettings(
            enabled = prefs[SettingsKeys.PRICES_ENABLED] ?: false,
            currency = prefs[SettingsKeys.PRICES_CURRENCY].orEmpty(),
        )
    }

    override suspend fun savePriceSettings(settings: PriceSettings) {
        store.edit { prefs ->
            prefs[SettingsKeys.PRICES_ENABLED] = settings.enabled
            if (settings.currency.isBlank()) {
                prefs.remove(SettingsKeys.PRICES_CURRENCY)
            } else {
                prefs[SettingsKeys.PRICES_CURRENCY] = settings.currency
            }
        }
    }

    override fun providerConfig(provider: TranslationProvider): Flow<ProviderConfig> = store.data.map { prefs ->
        val prefix = SettingsKeys.providerPrefix(provider.id)
        val saved = prefs.asMap()
            .filterKeys { it.name.startsWith(prefix) }
            .mapNotNull { (key, value) -> (value as? String)?.let { key.name.removePrefix(prefix) to it } }
        ProviderConfig(provider.defaultConfig.values + saved)
    }

    /** Values are trimmed; provider-specific clean-up is done by the provider's `normalize`. */
    override suspend fun saveProviderConfig(provider: TranslationProvider, config: ProviderConfig) {
        store.edit { prefs ->
            config.values.forEach { (key, raw) ->
                val prefKey = SettingsKeys.providerValue(provider.id, key)
                val value = raw.trim()
                if (value == provider.defaultConfig.values[key]) prefs.remove(prefKey) else prefs[prefKey] = value
            }
        }
    }

    override suspend fun saveApiKey(providerId: String, key: String) {
        store.edit { it[SettingsKeys.apiKey(providerId)] = cipher.encrypt(key.trim()) }
    }

    override suspend fun hasApiKey(providerId: String): Boolean =
        store.data.first()[SettingsKeys.apiKey(providerId)] != null

    override suspend fun apiKey(providerId: String): String? {
        val blob = store.data.first()[SettingsKeys.apiKey(providerId)] ?: return null
        return runCatching { cipher.decrypt(blob) }.getOrNull()
    }

    override suspend fun clearApiKey(providerId: String) {
        store.edit { it.remove(SettingsKeys.apiKey(providerId)) }
    }
}
