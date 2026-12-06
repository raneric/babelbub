package app.babelbub.provider.cloud

import androidx.compose.runtime.Composable
import app.babelbub.core.PerfLog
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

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
            val user = TranslationPrompt.user(segments)
            val (response, httpMs) = PerfLog.timed {
                JsonHttp.post(url(config), headers(apiKey.orEmpty()), body(config, TranslationPrompt.system(target), user))
            }
            PerfLog.log("HTTP ${httpMs} ms to ${config[MODEL]}: ${segments.size} paragraphs, ${user.length} chars sent, ${usageOf(response)}")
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

/**
 * Token counts from a reply, for [PerfLog]: `usage` (OpenAI-compatible and Anthropic) or
 * `usageMetadata` (Gemini). Reasoning tokens are listed apart: a model that thinks before
 * answering is slow for that reason alone.
 */
internal fun usageOf(response: JsonObject): String {
    fun JsonObject?.long(vararg path: String): Long? {
        var node: Any? = this
        for (key in path) node = (node as? JsonObject)?.get(key)
        return (node as? JsonPrimitive)?.longOrNull
    }
    val usage = response["usage"].asObject()
    val gemini = response["usageMetadata"].asObject()
    val input = usage.long("prompt_tokens") ?: usage.long("input_tokens") ?: gemini.long("promptTokenCount")
    val output = usage.long("completion_tokens") ?: usage.long("output_tokens") ?: gemini.long("candidatesTokenCount")
    val reasoning = usage.long("completion_tokens_details", "reasoning_tokens") ?: gemini.long("thoughtsTokenCount")
    if (input == null && output == null) return "no token counts in the reply"
    return buildString {
        append("tokens in ${input ?: "?"}, out ${output ?: "?"}")
        if (reasoning != null && reasoning > 0) append(" (reasoning $reasoning)")
    }
}
