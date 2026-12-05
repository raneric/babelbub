package app.tapslate.provider.cloud

import app.tapslate.core.http.ProviderException
import app.tapslate.provider.Requirement
import app.tapslate.provider.cloud.anthropic.AnthropicProvider
import app.tapslate.provider.cloud.gemini.GeminiProvider
import app.tapslate.provider.cloud.openai.OpenAiCompatibleProvider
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
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            gemini.url(config),
        )
        assertEquals(mapOf("x-goog-api-key" to "k"), gemini.headers("k"))
        assertEquals(
            """{"systemInstruction":{"parts":[{"text":"S"}]},""" +
                """"contents":[{"role":"user","parts":[{"text":"U"}]}],""" +
                """"generationConfig":{"temperature":0.2,"responseMimeType":"application/json"}}""",
            gemini.body(config, "S", "U").toString(),
        )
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
            """{"model":"gpt-4o-mini","temperature":0.2,"messages":[""" +
                """{"role":"system","content":"S"},{"role":"user","content":"U"}]}""",
            openAi.body(config, "S", "U").toString(),
        )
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
}
