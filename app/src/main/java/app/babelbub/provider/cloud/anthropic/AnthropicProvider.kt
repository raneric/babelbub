package app.babelbub.provider.cloud.anthropic

import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.cloud.LlmProvider
import app.babelbub.provider.cloud.asArray
import app.babelbub.provider.cloud.asObject
import app.babelbub.provider.cloud.asString
import app.babelbub.provider.cloud.noTextError
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Anthropic Messages API. */
class AnthropicProvider : LlmProvider() {
    override val id = "ANTHROPIC"
    override val label = "Anthropic"
    override val defaultConfig = config(model = "claude-haiku-5-5", baseUrl = "https://api.anthropic.com/v1")

    override fun url(config: ProviderConfig) = "${config[BASE_URL]}/messages"

    override fun headers(apiKey: String) = mapOf(
        "x-api-key" to apiKey,
        "anthropic-version" to "2023-06-01",
    )

    override fun body(config: ProviderConfig, system: String, user: String): JsonObject = buildJsonObject {
        put("model", config[MODEL])
        put("max_tokens", 4096)
        put("system", system)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                put("content", user)
            }
        }
    }

    /** The first text block; other block types (e.g. thinking) are skipped. */
    override fun extractText(response: JsonObject): String =
        response["content"].asArray()
            ?.mapNotNull { it.asObject() }
            ?.firstOrNull { it["type"].asString() == "text" }
            ?.get("text").asString()
            ?: throw noTextError(response["stop_reason"].asString()?.let { "stop reason: $it" })
}
