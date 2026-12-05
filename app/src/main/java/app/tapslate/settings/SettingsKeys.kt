package app.tapslate.settings

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** DataStore keys, shared by [SettingsRepository] and [FlatSettingsMigration]. */
internal object SettingsKeys {
    /** Selected provider id. Same key and values as before step 4 (ids equal the old enum names). */
    val PROVIDER = stringPreferencesKey("provider")
    val SCREEN_SCRIPT = stringPreferencesKey("screen_script")
    /** Layout of the stored settings; 2 = per-provider keys. */
    val VERSION = intPreferencesKey("settings_version")
    const val CURRENT_VERSION = 2

    /** Encrypted with [KeyCipher]. Unchanged since the first version. */
    fun apiKey(providerId: String) = stringPreferencesKey("api_key_$providerId")

    fun providerPrefix(providerId: String) = "provider.$providerId."
    fun providerValue(providerId: String, key: String) = stringPreferencesKey(providerPrefix(providerId) + key)
}
