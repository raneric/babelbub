package app.babelbub.provider.cloud

import app.babelbub.core.http.ProviderException
import app.babelbub.provider.Requirement
import app.babelbub.provider.cloud.anthropic.AnthropicProvider
import app.babelbub.provider.cloud.gemini.GeminiProvider
import app.babelbub.provider.cloud.openai.OpenAiCompatibleProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LlmProviderTest {

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    // region Gemini

    private val gemini = GeminiProvider()

    @Test
    fun geminiJoinsAllTextParts() {
        val response = json(
            """{"candidates":[{"content":{"parts":[{"text":"[{\"id\":0,"},{"text":"\"text\":\"Hi\"}]"}]}}]}""",
        )
        assertEquals("""[{"id":0,"text":"Hi"}]""", gemini.extractText(response))
    }

    @Test
    fun geminiRequestIsUnchanged() {
        val config = gemini.defaultConfig
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            gemini.url(config),
        )
        assertEquals(mapOf("x-goog-api-key" to "k"), gemini.headers("k"))
        assertEquals(
            """{"systemInstruction":{"parts":[{"text":"S"}]},""" +
                """"contents":[{"role":"user","parts":[{"text":"U"}]}],""" +
                """"generationConfig":{"responseMimeType":"application/json"}}""",
            gemini.body(config, "S", "U").toString(),
        )
    }

    @Test
    fun geminiSendsTemperatureOnlyToModelsBefore3() {
        fun generationConfig(model: String) =
            gemini.body(gemini.defaultConfig.with(LlmProvider.MODEL, model), "S", "U")["generationConfig"].toString()
        assertEquals("""{"temperature":0.2,"responseMimeType":"application/json"}""", generationConfig("gemini-2.5-flash"))
        assertEquals("""{"temperature":0.2,"responseMimeType":"application/json"}""", generationConfig("gemini-1.5-pro"))
        assertEquals("""{"responseMimeType":"application/json"}""", generationConfig("gemini-3.8-flash"))
    }

    // endregion

    // region OpenAI-compatible

    private val openAi = OpenAiCompatibleProvider()

    @Test
    fun openAiReadsStringContent() {
        val response = json("""{"choices":[{"message":{"role":"assistant","content":"[]"}}]}""")
        assertEquals("[]", openAi.extractText(response))
    }

    @Test
    fun openAiKeepsOnlyTextPartsOfListContent() {
        val response = json(
            """{"choices":[{"message":{"content":[""" +
                """{"type":"thinking","thinking":[{"type":"text","text":"hmm"}]},""" +
                """{"type":"text","text":"[{\"id\":1,"},{"type":"text","text":"\"text\":\"Yo\"}]"}""" +
                """]}}]}""",
        )
        assertEquals("""[{"id":1,"text":"Yo"}]""", openAi.extractText(response))
    }

    @Test(expected = IOException::class)
    fun openAiEmptyContentThrows() {
        openAi.extractText(json("""{"choices":[{"message":{"content":null}}]}"""))
    }

    @Test(expected = IOException::class)
    fun openAiObjectContentThrows() {
        openAi.extractText(json("""{"choices":[{"message":{"content":{"a":1}}}]}"""))
    }

    @Test
    fun openAiRequestIsUnchanged() {
        val config = openAi.defaultConfig.with(LlmProvider.BASE_URL, "http://localhost:11434/v1")
        assertEquals("http://localhost:11434/v1/chat/completions", openAi.url(config))
        assertEquals(mapOf("Authorization" to "Bearer k"), openAi.headers("k"))
        // Local servers like Ollama take no key: no header at all.
        assertTrue(openAi.headers("").isEmpty())
        assertEquals(
            """{"model":"llama3","temperature":0.2,"messages":[""" +
                """{"role":"system","content":"S"},{"role":"user","content":"U"}]}""",
            openAi.body(config.with(LlmProvider.MODEL, "llama3"), "S", "U").toString(),
        )
    }

    @Test
    fun openAiReasoningModelsGetReasoningOffInsteadOfTemperature() {
        fun options(model: String) = openAi.body(openAi.defaultConfig.with(LlmProvider.MODEL, model), "S", "U")
            .filterKeys { it == "temperature" || it == "reasoning_effort" }.toString()
        assertEquals("""{reasoning_effort="none"}""", options("gpt-6-luna"))
        assertEquals("""{reasoning_effort="none"}""", options("gpt-5.4-mini"))
        assertEquals("""{temperature=0.2}""", options("gpt-4o-mini"))
        assertEquals("""{temperature=0.2}""", options("mistral-small-latest"))
    }

    // endregion

    // region Anthropic

    private val anthropic = AnthropicProvider()

    @Test
    fun anthropicReadsFirstTextBlock() {
        val response = json(
            """{"content":[{"type":"thinking","thinking":"..."},{"type":"text","text":"[]"},{"type":"text","text":"x"}]}""",
        )
        assertEquals("[]", anthropic.extractText(response))
    }

    @Test
    fun anthropicRequestIsUnchanged() {
        val config = anthropic.defaultConfig
        assertEquals("https://api.anthropic.com/v1/messages", anthropic.url(config))
        assertEquals(mapOf("x-api-key" to "k", "anthropic-version" to "2023-06-01"), anthropic.headers("k"))
        assertEquals(
            """{"model":"claude-haiku-5-5","max_tokens":4096,"system":"S",""" +
                """"messages":[{"role":"user","content":"U"}]}""",
            anthropic.body(config, "S", "U").toString(),
        )
    }

    // endregion

    // region Missing fields give readable errors, not NullPointerException

    private fun noTextMessage(block: () -> Unit): String =
        assertThrows(ProviderException::class.java) { block() }.message!!

    @Test
    fun geminiBlockedPrompt() {
        val response = json("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        assertEquals("Gemini blocked this text (SAFETY).", noTextMessage { gemini.extractText(response) })
    }

    @Test
    fun geminiCandidateWithoutContent() {
        val response = json("""{"candidates":[{"finishReason":"MAX_TOKENS"}]}""")
        assertEquals(
            "The provider returned no text (finish reason: MAX_TOKENS).",
            noTextMessage { gemini.extractText(response) },
        )
    }

    @Test
    fun openAiWithoutChoices() {
        assertEquals("The provider returned no text.", noTextMessage { openAi.extractText(json("""{"id":"x"}""")) })
        assertEquals("The provider returned no text.", noTextMessage { openAi.extractText(json("""{"choices":[]}""")) })
    }

    @Test
    fun anthropicWithoutTextBlock() {
        val response = json("""{"content":[],"stop_reason":"max_tokens"}""")
        assertEquals(
            "The provider returned no text (stop reason: max_tokens).",
            noTextMessage { anthropic.extractText(response) },
        )
    }

    // endregion

    // region Local servers

    private fun openAiAt(baseUrl: String) = openAi.defaultConfig.with(LlmProvider.BASE_URL, baseUrl)

    @Test
    fun localServerNeedsNoKey() = runTest {
        listOf("http://localhost:11434/v1", "http://192.168.1.20:1234/v1", "http://10.0.2.2:11434/v1/").forEach {
            assertNull(it, openAi.missingRequirement(openAiAt(it), hasApiKey = false))
        }
    }

    @Test
    fun internetServerStillNeedsKey() = runTest {
        assertEquals(Requirement.ApiKey, openAi.missingRequirement(openAiAt("https://openrouter.ai/api/v1"), false))
        assertEquals(Requirement.ApiKey, anthropic.missingRequirement(anthropic.defaultConfig, false))
    }

    @Test
    fun plainHttpToInternetHostIsBlocked() = runTest {
        assertEquals(Requirement.BaseUrl, openAi.missingRequirement(openAiAt("http://api.openai.com/v1"), true))
        assertEquals(Requirement.BaseUrl, openAi.missingRequirement(openAiAt("api.openai.com/v1"), true))
        assertEquals(Requirement.BaseUrl, openAi.missingRequirement(openAiAt(""), true))
    }

    // endregion

    @Test
    fun requirementsInDisplayOrder() = runTest {
        val config = gemini.defaultConfig
        assertEquals(Requirement.ApiKey, gemini.missingRequirement(config, hasApiKey = false))
        assertEquals(
            Requirement.Model,
            gemini.missingRequirement(config.with(LlmProvider.MODEL, " ").with(LlmProvider.TARGET_LANGUAGE, ""), true),
        )
        assertEquals(Requirement.TargetLanguage, gemini.missingRequirement(config.with(LlmProvider.TARGET_LANGUAGE, ""), true))
        assertNull(gemini.missingRequirement(config, hasApiKey = true))
    }

    // region Token counts for the timing log

    @Test
    fun usageReadsEveryProviderShape() {
        assertEquals(
            "tokens in 812, out 640",
            usageOf(json("""{"usage":{"prompt_tokens":812,"completion_tokens":640,"total_tokens":1452}}""")),
        )
        assertEquals(
            "tokens in 10, out 20 (reasoning 300)",
            usageOf(json("""{"usage":{"prompt_tokens":10,"completion_tokens":20,"completion_tokens_details":{"reasoning_tokens":300}}}""")),
        )
        assertEquals("tokens in 5, out 7", usageOf(json("""{"usage":{"input_tokens":5,"output_tokens":7}}""")))
        assertEquals(
            "tokens in 3, out 4 (reasoning 9)",
            usageOf(json("""{"usageMetadata":{"promptTokenCount":3,"candidatesTokenCount":4,"thoughtsTokenCount":9}}""")),
        )
        assertEquals("no token counts in the reply", usageOf(json("""{"choices":[]}""")))
    }

    // endregion
}
