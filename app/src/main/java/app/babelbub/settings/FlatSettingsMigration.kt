package app.babelbub.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * Moves settings saved before per-provider storage (one flat set of keys) to the
 * `provider.<id>.<key>` layout, without losing anything. API keys are untouched.
 *
 * The provider ids below are the ones that existed in the flat layout. They are history,
 * not a list to extend: providers added later never had flat settings.
 */
internal object FlatSettingsMigration : DataMigration<Preferences> {
    private val MODEL = stringPreferencesKey("model")
    private val BASE_URL = stringPreferencesKey("base_url")
    private val TARGET_LANGUAGE = stringPreferencesKey("target_language")
    private val OFFLINE_SOURCE = stringPreferencesKey("offline_source_language")
    private val OFFLINE_TARGET = stringPreferencesKey("offline_target_language")
    private val OFFLINE_WIFI_ONLY = booleanPreferencesKey("offline_wifi_only")

    /** The flat layout's default when no provider was saved. */
    private const val OLD_DEFAULT_PROVIDER = "GEMINI"
    private val OLD_CLOUD_PROVIDERS = listOf("GEMINI", "OPENAI_COMPATIBLE", "ANTHROPIC")
    private const val OLD_OFFLINE_PROVIDER = "OFFLINE"

    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
        val hasFlatKeys = MODEL in currentData || OFFLINE_SOURCE in currentData || SettingsKeys.PROVIDER in currentData
        return hasFlatKeys && (currentData[SettingsKeys.VERSION] ?: 0) < SettingsKeys.PER_PROVIDER_VERSION
    }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        // The provider key stays as is: it becomes AppSettings.providerId.
        val stored = currentData[SettingsKeys.PROVIDER] ?: OLD_DEFAULT_PROVIDER
        fun put(providerId: String, key: String, value: String?) {
            if (value != null) prefs[SettingsKeys.providerValue(providerId, key)] = value
        }

        // Model and base URL belonged to the provider selected when they were saved.
        if (stored in OLD_CLOUD_PROVIDERS) {
            put(stored, "model", currentData[MODEL])
            put(stored, "baseUrl", currentData[BASE_URL])
        }
        // The language to translate into is a user preference, not provider-specific in practice.
        OLD_CLOUD_PROVIDERS.forEach { put(it, "targetLanguage", currentData[TARGET_LANGUAGE]) }

        put(OLD_OFFLINE_PROVIDER, "source", currentData[OFFLINE_SOURCE])
        put(OLD_OFFLINE_PROVIDER, "target", currentData[OFFLINE_TARGET])
        put(OLD_OFFLINE_PROVIDER, "wifiOnly", currentData[OFFLINE_WIFI_ONLY]?.toString())

        listOf(MODEL, BASE_URL, TARGET_LANGUAGE, OFFLINE_SOURCE, OFFLINE_TARGET, OFFLINE_WIFI_ONLY)
            .forEach { prefs.remove(it) }
        // Later migrations take it from here.
        prefs[SettingsKeys.VERSION] = SettingsKeys.PER_PROVIDER_VERSION
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}
