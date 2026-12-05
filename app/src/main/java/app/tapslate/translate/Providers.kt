package app.tapslate.translate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Requests go straight to the provider the user picked. Nothing passes through a Tapslate server. */
internal object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun postJson(url: String, headers: Map<String, String>, body: JsonObject): JsonObject =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .post(body.toString().toRequestBody(JSON))
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: ${text.take(300)}")
                }
                TranslationPrompt.json.parseToJsonElement(text).jsonObject
            }
        }
}

/** OpenAI, OpenRouter, Mistral, Groq, DeepSeek, Ollama, LM Studio, … */
class OpenAiCompatibleTranslator(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
) : Translator {
    override suspend fun translate(segments: List<TextSegment>, targetLanguage: String): Map<Int, String> {
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", TranslationPrompt.system(targetLanguage))
                }
                addJsonObject {
                    put("role", "user")
                    put("content", TranslationPrompt.user(segments))
                }
            }
        }
        val headers = buildMap {
            if (apiKey.isNotBlank()) put("Authorization", "Bearer $apiKey")
        }
        val response = Http.postJson("$baseUrl/chat/completions", headers, body)
        val message = response["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject
        return TranslationPrompt.parse(messageText(message["content"]))
    }

    /**
     * Most servers send `content` as a string. Some (e.g. Mistral's Magistral reasoning models)
     * send a list of parts like `{"type":"thinking",…}` and `{"type":"text","text":"…"}`;
     * keep only the text parts.
     */
    private fun messageText(content: JsonElement?): String = when (content) {
        null, JsonNull -> throw IOException("The provider returned an empty reply")
        is JsonPrimitive -> content.content
        is JsonArray -> content.joinToString("") { part ->
            val obj = part as? JsonObject
            if (obj?.get("type")?.jsonPrimitive?.content == "text") {
                obj["text"]?.jsonPrimitive?.content.orEmpty()
            } else {
                ""
            }
        }
        is JsonObject -> throw IOException("Unexpected reply format from the provider")
    }
}

class AnthropicTranslator(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
) : Translator {
    override suspend fun translate(segments: List<TextSegment>, targetLanguage: String): Map<Int, String> {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 4096)
            put("system", TranslationPrompt.system(targetLanguage))
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", TranslationPrompt.user(segments))
                }
            }
        }
        val headers = mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01",
        )
        val response = Http.postJson("$baseUrl/messages", headers, body)
        val content = response["content"]!!.jsonArray
            .first { it.jsonObject["type"]?.jsonPrimitive?.content == "text" }
            .jsonObject["text"]!!.jsonPrimitive.content
        return TranslationPrompt.parse(content)
    }
}

class GeminiTranslator(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
) : Translator {
    override suspend fun translate(segments: List<TextSegment>, targetLanguage: String): Map<Int, String> {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    addJsonObject { put("text", TranslationPrompt.system(targetLanguage)) }
                }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", TranslationPrompt.user(segments)) }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            }
        }
        val headers = mapOf("x-goog-api-key" to apiKey)
        val response = Http.postJson("$baseUrl/models/$model:generateContent", headers, body)
        val content = response["candidates"]!!.jsonArray[0]
            .jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray
            .joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
        return TranslationPrompt.parse(content)
    }
}
