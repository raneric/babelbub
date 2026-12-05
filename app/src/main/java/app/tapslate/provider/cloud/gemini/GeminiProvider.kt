package app.tapslate.provider.cloud.gemini

import app.tapslate.core.http.ProviderException
import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.cloud.LlmProvider
import app.tapslate.provider.cloud.asArray
import app.tapslate.provider.cloud.asObject
import app.tapslate.provider.cloud.asString
import app.tapslate.provider.cloud.noTextError
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Google Gemini API (has a free tier). */
class GeminiProvider : LlmProvider() {
    override val id = "GEMINI"
    override val label = "Google Gemini"
    override val defaultConfig = config(
        model = "gemini-3.5-flash-lite",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
    )

    override fun url(config: ProviderConfig) = "${config[BASE_URL]}/models/${config[MODEL]}:generateContent"

    override fun headers(apiKey: String) = mapOf("x-goog-api-key" to apiKey)

    override fun body(config: ProviderConfig, system: String, user: String): JsonObject = buildJsonObject {
        putJsonObject("systemInstruction") {
            putJsonArray("parts") {
                addJsonObject { put("text", system) }
            }
        }
        putJsonArray("contents") {
            addJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    addJsonObject { put("text", user) }
                }
            }
        }
        putJsonObject("generationConfig") {
            // Gemini 3 deprecated temperature and asks to remove it; older models still use it.
            if (TAKES_TEMPERATURE.containsMatchIn(config[MODEL])) put("temperature", 0.2)
            put("responseMimeType", "application/json")
        }
    }

    override fun extractText(response: JsonObject): String {
        val candidate = response["candidates"].asArray()?.firstOrNull().asObject()
        if (candidate == null) {
            // A blocked prompt comes back with no candidates and a block reason.
            val blocked = response["promptFeedback"].asObject()?.get("blockReason").asString()
            throw blocked?.let { ProviderException("Gemini blocked this text ($it).") } ?: noTextError()
        }
        val parts = candidate["content"].asObject()?.get("parts").asArray()
        val text = parts?.joinToString("") { it.asObject()?.get("text").asString().orEmpty() }
        if (text.isNullOrEmpty()) {
            throw noTextError(candidate["finishReason"].asString()?.let { "finish reason: $it" })
        }
        return text
    }
}

/** Gemini 1.x and 2.x. */
private val TAKES_TEMPERATURE = Regex("""^gemini-[12][.-]""")
