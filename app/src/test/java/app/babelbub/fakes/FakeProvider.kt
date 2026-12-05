package app.babelbub.fakes

import androidx.compose.runtime.Composable
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.ProviderUiContext
import app.babelbub.provider.Requirement
import app.babelbub.provider.TranslationProvider
import app.babelbub.translate.Translator

/**
 * A provider that exists only in tests: proves a new provider works without touching
 * other files. Translates every segment to "[id] text"; needs a "model" when [needsApiKey].
 */
class FakeProvider(
    override val id: String = "FAKE",
    override val needsApiKey: Boolean = true,
    /** Like an OpenAI-compatible provider pointed at a local server when it returns false. */
    private val keyRequired: (ProviderConfig) -> Boolean = { needsApiKey },
) : TranslationProvider {
    override val label = "Fake"
    override val defaultConfig = ProviderConfig(mapOf("model" to "fake-1"))
    val createdWith = mutableListOf<Pair<ProviderConfig, String?>>()
    /** The texts of each batch actually sent to a translator. */
    val translated = mutableListOf<List<String>>()

    override suspend fun missingRequirement(config: ProviderConfig, hasApiKey: Boolean): Requirement? = when {
        requiresApiKey(config) && !hasApiKey -> Requirement.ApiKey
        config["model"].isBlank() -> Requirement.Model
        else -> null
    }

    override fun requiresApiKey(config: ProviderConfig) = keyRequired(config)

    override fun createTranslator(config: ProviderConfig, apiKey: String?): Translator {
        createdWith += config to apiKey
        return Translator { segments ->
            translated += segments.map { it.text }
            segments.associate { it.id to "[${it.id}] ${it.text}" }
        }
    }

    @Composable
    override fun ConfigSection(config: ProviderConfig, onChange: (ProviderConfig) -> Unit, ui: ProviderUiContext) = Unit
}
