package app.tapslate.provider.cloud.gemini

import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.cloud.LlmProvider
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Google Gemini API (has a free tier). */
class GeminiProvider : LlmProvider() {
    override val id = "GEMINI"
    override val label = "Google Gemini"
    override val defaultConfig = config(
        model = "gemini-2.5-flash",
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
            put("temperature", 0.2)
            put("responseMimeType", "application/json")
        }
    }

    override fun extractText(response: JsonObject): String =
        response["candidates"]!!.jsonArray[0]
            .jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray
            .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
}
