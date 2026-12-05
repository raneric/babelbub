package app.tapslate.settings

import kotlinx.coroutines.flow.Flow

/** Saved settings and encrypted API keys. An interface so screens can be tested with a fake. */
interface SettingsStore {
    val settings: Flow<Settings>
    suspend fun save(settings: Settings)
    suspend fun saveApiKey(provider: Provider, apiKey: String)
    suspend fun hasApiKey(provider: Provider): Boolean
    suspend fun apiKey(provider: Provider): String?
    suspend fun clearApiKey(provider: Provider)
}
