package app.tapslate.provider.cloud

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
