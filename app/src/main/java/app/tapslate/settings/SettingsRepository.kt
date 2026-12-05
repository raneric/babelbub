package app.tapslate.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.dataStore

    private object Keys {
        val PROVIDER = stringPreferencesKey("provider")
        val MODEL = stringPreferencesKey("model")
        val BASE_URL = stringPreferencesKey("base_url")
        val TARGET_LANGUAGE = stringPreferencesKey("target_language")
        fun apiKey(provider: Provider) = stringPreferencesKey("api_key_${provider.name}")
    }

    val settings: Flow<Settings> = store.data.map { prefs ->
        val provider = prefs[Keys.PROVIDER]
            ?.let { runCatching { Provider.valueOf(it) }.getOrNull() }
            ?: Provider.GEMINI
        Settings(
            provider = provider,
            model = prefs[Keys.MODEL] ?: provider.defaultModel,
            baseUrl = prefs[Keys.BASE_URL] ?: provider.defaultBaseUrl,
            targetLanguage = prefs[Keys.TARGET_LANGUAGE] ?: "English",
        )
    }

    suspend fun save(settings: Settings) {
        store.edit { prefs ->
            prefs[Keys.PROVIDER] = settings.provider.name
            prefs[Keys.MODEL] = settings.model.trim()
            prefs[Keys.BASE_URL] = settings.baseUrl.trim().trimEnd('/')
            prefs[Keys.TARGET_LANGUAGE] = settings.targetLanguage.trim()
        }
    }

    suspend fun saveApiKey(provider: Provider, apiKey: String) {
        store.edit { it[Keys.apiKey(provider)] = KeyVault.encrypt(apiKey.trim()) }
    }

    suspend fun hasApiKey(provider: Provider): Boolean =
        store.data.first()[Keys.apiKey(provider)] != null

    suspend fun apiKey(provider: Provider): String? {
        val blob = store.data.first()[Keys.apiKey(provider)] ?: return null
        return runCatching { KeyVault.decrypt(blob) }.getOrNull()
    }

    suspend fun clearApiKey(provider: Provider) {
        store.edit { it.remove(Keys.apiKey(provider)) }
    }
}
