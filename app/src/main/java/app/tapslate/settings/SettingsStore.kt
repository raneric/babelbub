package app.tapslate.settings

import kotlinx.coroutines.flow.Flow

/** Saved settings and encrypted API keys. An interface so screens can be tested with a fake. */
interface SettingsStore {
    val settings: Flow<Settings>
    suspend fun save(settings: Settings)
    suspend fun saveApiKey(providerId: String, apiKey: String)
    suspend fun hasApiKey(providerId: String): Boolean
    suspend fun apiKey(providerId: String): String?
    suspend fun clearApiKey(providerId: String)
}
