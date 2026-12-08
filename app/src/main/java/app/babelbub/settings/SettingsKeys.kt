package app.babelbub.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** DataStore keys, shared by [SettingsRepository] and [FlatSettingsMigration]. */
internal object SettingsKeys {
    /** Selected provider id. Same key and values as before step 4 (ids equal the old enum names). */
    val PROVIDER = stringPreferencesKey("provider")
    val SCREEN_SCRIPT = stringPreferencesKey("screen_script")
    /** [PriceSettings]. */
    val PRICES_ENABLED = booleanPreferencesKey("prices_enabled")
    val PRICES_CURRENCY = stringPreferencesKey("prices_currency")
    /**
     * Layout of the stored settings: 2 = per-provider keys, 3 = values equal to a provider's
     * default are no longer stored (see [RetiredDefaultsMigration]).
     */
    val VERSION = intPreferencesKey("settings_version")
    const val PER_PROVIDER_VERSION = 2
    const val CURRENT_VERSION = 3

    /** Encrypted with [KeyCipher]. Unchanged since the first version. */
    fun apiKey(providerId: String) = stringPreferencesKey("api_key_$providerId")

    fun providerPrefix(providerId: String) = "provider.$providerId."
    fun providerValue(providerId: String, key: String) = stringPreferencesKey(providerPrefix(providerId) + key)
}
