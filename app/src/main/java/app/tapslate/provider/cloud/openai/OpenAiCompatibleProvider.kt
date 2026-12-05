package app.tapslate.provider.cloud.openai

import app.tapslate.core.http.LocalNetwork
import app.tapslate.core.http.ProviderException
import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.cloud.LlmProvider
import app.tapslate.provider.cloud.asArray
import app.tapslate.provider.cloud.asObject
import app.tapslate.provider.cloud.asString
import app.tapslate.provider.cloud.noTextError
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** OpenAI, OpenRouter, Mistral, Groq, DeepSeek, Ollama, LM Studio, … */
class OpenAiCompatibleProvider : LlmProvider() {
    override val id = "OPENAI_COMPATIBLE"
    override val label = "OpenAI-compatible"
    override val defaultConfig = config(model = "gpt-4o-mini", baseUrl = "https://api.openai.com/v1")
    override val showsBaseUrl = true

    override fun url(config: ProviderConfig) = "${config[BASE_URL]}/chat/completions"

    /** Local servers (Ollama, LM Studio, a PC on the LAN) usually run without a key. */
    override fun requiresApiKey(config: ProviderConfig) = !LocalNetwork.isLocalUrl(config[BASE_URL])

    /** No header without a key: local servers like Ollama need none. */
    override fun headers(apiKey: String) = buildMap {
        if (apiKey.isNotBlank()) put("Authorization", "Bearer $apiKey")
    }

    override fun body(config: ProviderConfig, system: String, user: String): JsonObject = buildJsonObject {
        put("model", config[MODEL])
        put("temperature", 0.2)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "system")
                put("content", system)
            }
            addJsonObject {
                put("role", "user")
                put("content", user)
            }
        }
    }

    override fun extractText(response: JsonObject): String {
        val choice = response["choices"].asArray()?.firstOrNull().asObject() ?: throw noTextError()
        val message = choice["message"].asObject()
            ?: throw noTextError(choice["finish_reason"].asString()?.let { "finish reason: $it" })
        return messageText(message["content"])
    }

    /**
     * Most servers send `content` as a string. Some (e.g. Mistral's Magistral reasoning models)
     * send a list of parts like `{"type":"thinking",…}` and `{"type":"text","text":"…"}`;
     * keep only the text parts.
     */
    private fun messageText(content: JsonElement?): String = when (content) {
        null, JsonNull -> throw noTextError()
        is JsonPrimitive -> content.content
        is JsonArray -> content.joinToString("") { part ->
            val obj = part as? JsonObject
            if (obj?.get("type").asString() == "text") {
                obj?.get("text").asString().orEmpty()
            } else {
                ""
            }
        }
        is JsonObject -> throw ProviderException("Unexpected reply format from the provider.")
    }
}
