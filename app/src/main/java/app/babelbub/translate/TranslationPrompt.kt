package app.babelbub.translate

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
        val items = try {
            json.decodeFromString<List<Item>>(raw.substring(start, end + 1))
        } catch (e: SerializationException) {
            throw IllegalArgumentException("The model's reply wasn't in the expected translation format", e)
        }
        return items.associate { it.id to it.text }
    }
}
