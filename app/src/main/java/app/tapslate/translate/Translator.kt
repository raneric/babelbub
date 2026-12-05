package app.tapslate.translate

import android.graphics.Rect
import app.tapslate.provider.offline.LanguagePackRepository
import app.tapslate.settings.Provider
import app.tapslate.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One block of text found on screen, with where it was. */
data class TextSegment(val id: Int, val text: String, val bounds: Rect)

interface Translator {
    /** Returns translated text keyed by [TextSegment.id]. */
    suspend fun translate(segments: List<TextSegment>, targetLanguage: String): Map<Int, String>
}

object TranslatorFactory {
    /**
     * [apiKey] may be null only for providers that don't need one (offline).
     * [packs] tells the offline translator which language packs are on the phone.
     */
    fun create(settings: Settings, apiKey: String?, packs: LanguagePackRepository): Translator = when (settings.provider) {
        Provider.GEMINI -> GeminiTranslator(settings.baseUrl, settings.model, apiKey.orEmpty())
        Provider.OPENAI_COMPATIBLE -> OpenAiCompatibleTranslator(settings.baseUrl, settings.model, apiKey.orEmpty())
        Provider.ANTHROPIC -> AnthropicTranslator(settings.baseUrl, settings.model, apiKey.orEmpty())
        Provider.OFFLINE -> OfflineTranslator(
            settings.offlineSourceLanguage,
            settings.offlineTargetLanguage,
            packs,
        )
    }
}

@Serializable
internal data class Item(val id: Int, val text: String)

/** Prompt and response format shared by every provider. */
internal object TranslationPrompt {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun system(targetLanguage: String) = """
        You are a translation engine inside a screen translator.
        Translate the "text" of every item into $targetLanguage.
        Rules:
        - Reply with ONLY a JSON array of objects {"id": number, "text": string}. No prose, no code fences.
        - Keep every id exactly once, in the same order.
        - Keep numbers, URLs, e-mail addresses, @handles and code unchanged.
        - If an item is already in $targetLanguage, return it unchanged.
        - Keep it short: the translation must fit roughly the same space on screen.
    """.trimIndent()

    fun user(segments: List<TextSegment>): String =
        json.encodeToString(segments.map { Item(it.id, it.text) })

    fun parse(raw: String): Map<Int, String> {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        require(start >= 0 && end > start) { "The model did not return a JSON array" }
        val items = json.decodeFromString<List<Item>>(raw.substring(start, end + 1))
        return items.associate { it.id to it.text }
    }
}
