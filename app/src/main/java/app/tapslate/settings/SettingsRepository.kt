package app.tapslate.settings

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.tapslate.ocr.ScreenScript
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** [SettingsStore] backed by DataStore; API keys are encrypted with [KeyVault]. */
class SettingsRepository(context: Context) : SettingsStore {
    private val store = context.applicationContext.dataStore

    private object Keys {
        val PROVIDER = stringPreferencesKey("provider")
        val MODEL = stringPreferencesKey("model")
        val BASE_URL = stringPreferencesKey("base_url")
        val TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val OFFLINE_SOURCE = stringPreferencesKey("offline_source_language")
        val OFFLINE_TARGET = stringPreferencesKey("offline_target_language")
        val OFFLINE_WIFI_ONLY = booleanPreferencesKey("offline_wifi_only")
        val SCREEN_SCRIPT = stringPreferencesKey("screen_script")
        fun apiKey(providerId: String) = stringPreferencesKey("api_key_$providerId")
    }

    /** Unset values stay null: the provider's defaults apply (see `configFor`). */
    override val settings: Flow<Settings> = store.data.map { prefs ->
        Settings(
            // Provider ids equal the old enum names, so saved selections still load.
            providerId = prefs[Keys.PROVIDER] ?: Settings().providerId,
            model = prefs[Keys.MODEL],
            baseUrl = prefs[Keys.BASE_URL],
            targetLanguage = prefs[Keys.TARGET_LANGUAGE],
            offlineSourceLanguage = prefs[Keys.OFFLINE_SOURCE],
            offlineTargetLanguage = prefs[Keys.OFFLINE_TARGET],
            offlineWifiOnly = prefs[Keys.OFFLINE_WIFI_ONLY],
            screenScript = prefs[Keys.SCREEN_SCRIPT]
                ?.let { runCatching { ScreenScript.valueOf(it) }.getOrNull() }
                ?: ScreenScript.LATIN,
        )
    }

    override suspend fun save(settings: Settings) {
        store.edit { prefs ->
            prefs[Keys.PROVIDER] = settings.providerId
            prefs.putOrRemove(Keys.MODEL, settings.model?.trim())
            prefs.putOrRemove(Keys.BASE_URL, settings.baseUrl?.trim()?.trimEnd('/'))
            prefs.putOrRemove(Keys.TARGET_LANGUAGE, settings.targetLanguage?.trim())
            prefs.putOrRemove(Keys.OFFLINE_SOURCE, settings.offlineSourceLanguage)
            prefs.putOrRemove(Keys.OFFLINE_TARGET, settings.offlineTargetLanguage)
            prefs.putOrRemove(Keys.OFFLINE_WIFI_ONLY, settings.offlineWifiOnly)
            prefs[Keys.SCREEN_SCRIPT] = settings.screenScript.name
        }
    }

    override suspend fun saveApiKey(providerId: String, apiKey: String) {
        store.edit { it[Keys.apiKey(providerId)] = KeyVault.encrypt(apiKey.trim()) }
    }

    override suspend fun hasApiKey(providerId: String): Boolean =
        store.data.first()[Keys.apiKey(providerId)] != null

    override suspend fun apiKey(providerId: String): String? {
        val blob = store.data.first()[Keys.apiKey(providerId)] ?: return null
        return runCatching { KeyVault.decrypt(blob) }.getOrNull()
    }

    override suspend fun clearApiKey(providerId: String) {
        store.edit { it.remove(Keys.apiKey(providerId)) }
    }

    private fun <T> MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }
}
