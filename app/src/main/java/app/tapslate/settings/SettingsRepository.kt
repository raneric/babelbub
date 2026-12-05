package app.tapslate.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
        fun apiKey(provider: Provider) = stringPreferencesKey("api_key_${provider.name}")
    }

    override val settings: Flow<Settings> = store.data.map { prefs ->
        val provider = prefs[Keys.PROVIDER]
            ?.let { runCatching { Provider.valueOf(it) }.getOrNull() }
            ?: Provider.GEMINI
        Settings(
            provider = provider,
            model = prefs[Keys.MODEL] ?: provider.defaultModel,
            baseUrl = prefs[Keys.BASE_URL] ?: provider.defaultBaseUrl,
            targetLanguage = prefs[Keys.TARGET_LANGUAGE] ?: "English",
            offlineSourceLanguage = prefs[Keys.OFFLINE_SOURCE] ?: Settings.AUTO_DETECT,
            offlineTargetLanguage = prefs[Keys.OFFLINE_TARGET] ?: "en",
            offlineWifiOnly = prefs[Keys.OFFLINE_WIFI_ONLY] ?: true,
            screenScript = prefs[Keys.SCREEN_SCRIPT]
                ?.let { runCatching { ScreenScript.valueOf(it) }.getOrNull() }
                ?: ScreenScript.LATIN,
        )
    }

    override suspend fun save(settings: Settings) {
        store.edit { prefs ->
            prefs[Keys.PROVIDER] = settings.provider.name
            prefs[Keys.MODEL] = settings.model.trim()
            prefs[Keys.BASE_URL] = settings.baseUrl.trim().trimEnd('/')
            prefs[Keys.TARGET_LANGUAGE] = settings.targetLanguage.trim()
            prefs[Keys.OFFLINE_SOURCE] = settings.offlineSourceLanguage
            prefs[Keys.OFFLINE_TARGET] = settings.offlineTargetLanguage
            prefs[Keys.OFFLINE_WIFI_ONLY] = settings.offlineWifiOnly
            prefs[Keys.SCREEN_SCRIPT] = settings.screenScript.name
        }
    }

    override suspend fun saveApiKey(provider: Provider, apiKey: String) {
        store.edit { it[Keys.apiKey(provider)] = KeyVault.encrypt(apiKey.trim()) }
    }

    override suspend fun hasApiKey(provider: Provider): Boolean =
        store.data.first()[Keys.apiKey(provider)] != null

    override suspend fun apiKey(provider: Provider): String? {
        val blob = store.data.first()[Keys.apiKey(provider)] ?: return null
        return runCatching { KeyVault.decrypt(blob) }.getOrNull()
    }

    override suspend fun clearApiKey(provider: Provider) {
        store.edit { it.remove(Keys.apiKey(provider)) }
    }
}
