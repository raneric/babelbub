package app.babelbub.provider.cloud

import androidx.compose.runtime.Composable
import app.babelbub.core.http.JsonHttp
import app.babelbub.core.http.LocalNetwork
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.ProviderUiContext
import app.babelbub.provider.Requirement
import app.babelbub.provider.TranslationProvider
import app.babelbub.provider.cloud.ui.LlmConfigFields
import app.babelbub.translate.TranslationPrompt
import app.babelbub.translate.Translator
import kotlinx.serialization.json.JsonObject

/**
 * Shared flow for AI providers: build the prompt → POST JSON → pull the reply text → parse.
 * Subclasses only describe their HTTP request and where the reply text is.
 *
 * Config keys: [MODEL], [BASE_URL], [TARGET_LANGUAGE].
 */
abstract class LlmProvider : TranslationProvider {
    override val needsApiKey = true

    /** Whether the settings show the Base URL field. */
    protected open val showsBaseUrl: Boolean = false

    internal abstract fun url(config: ProviderConfig): String
    internal abstract fun headers(apiKey: String): Map<String, String>
    internal abstract fun body(config: ProviderConfig, system: String, user: String): JsonObject
    /** The model's reply text. Throws if the response has none. */
    internal abstract fun extractText(response: JsonObject): String

    final override fun createTranslator(config: ProviderConfig, apiKey: String?): Translator =
        Translator { segments ->
            val target = config[TARGET_LANGUAGE]
            val response = JsonHttp.post(
                url(config),
                headers(apiKey.orEmpty()),
                body(config, TranslationPrompt.system(target), TranslationPrompt.user(segments)),
            )
            TranslationPrompt.parse(extractText(response))
        }

    override suspend fun missingRequirement(config: ProviderConfig, hasApiKey: Boolean): Requirement? = when {
        !LocalNetwork.isAllowedUrl(url(normalize(config))) -> Requirement.BaseUrl
        !hasApiKey && requiresApiKey(config) -> Requirement.ApiKey
        config[MODEL].isBlank() -> Requirement.Model
        config[TARGET_LANGUAGE].isBlank() -> Requirement.TargetLanguage
        else -> null
    }

    /** "https://host/v1/" and "https://host/v1" must build the same URLs. */
    override fun normalize(config: ProviderConfig): ProviderConfig =
        config.with(BASE_URL, config[BASE_URL].trim().trimEnd('/'))

    @Composable
    override fun ConfigSection(config: ProviderConfig, onChange: (ProviderConfig) -> Unit, ui: ProviderUiContext) =
        LlmConfigFields(
            config,
            onChange,
            ui.apiKey,
            showBaseUrl = showsBaseUrl,
            apiKeyOptional = !requiresApiKey(normalize(config)),
        )

    /** Default config shared by every AI provider; [TARGET_LANGUAGE] starts as English. */
    protected fun config(model: String, baseUrl: String) = ProviderConfig(
        mapOf(MODEL to model, BASE_URL to baseUrl, TARGET_LANGUAGE to "English"),
    )

    companion object {
        const val MODEL = "model"
        const val BASE_URL = "baseUrl"
        const val TARGET_LANGUAGE = "targetLanguage"
    }
}
