package app.tapslate.fakes

import app.tapslate.settings.Provider
import app.tapslate.settings.Settings
import app.tapslate.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory settings; API keys are stored in plain text. */
class FakeSettingsStore(initial: Settings = Settings()) : SettingsStore {
    private val state = MutableStateFlow(initial)
    val keys = mutableMapOf<Provider, String>()

    override val settings: Flow<Settings> = state
    val current: Settings get() = state.value

    override suspend fun save(settings: Settings) {
        state.value = settings
    }

    override suspend fun saveApiKey(provider: Provider, apiKey: String) {
        keys[provider] = apiKey
    }

    override suspend fun hasApiKey(provider: Provider) = provider in keys
    override suspend fun apiKey(provider: Provider) = keys[provider]
    override suspend fun clearApiKey(provider: Provider) {
        keys -= provider
    }
}
