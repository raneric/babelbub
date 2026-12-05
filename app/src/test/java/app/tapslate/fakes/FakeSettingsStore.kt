package app.tapslate.fakes

import app.tapslate.settings.Settings
import app.tapslate.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory settings; API keys are stored in plain text. */
class FakeSettingsStore(initial: Settings = Settings()) : SettingsStore {
    private val state = MutableStateFlow(initial)
    val keys = mutableMapOf<String, String>()

    override val settings: Flow<Settings> = state
    val current: Settings get() = state.value

    override suspend fun save(settings: Settings) {
        state.value = settings
    }

    override suspend fun saveApiKey(providerId: String, apiKey: String) {
        keys[providerId] = apiKey
    }

    override suspend fun hasApiKey(providerId: String) = providerId in keys
    override suspend fun apiKey(providerId: String) = keys[providerId]
    override suspend fun clearApiKey(providerId: String) {
        keys -= providerId
    }
}
