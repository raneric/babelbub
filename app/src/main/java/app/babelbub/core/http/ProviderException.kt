package app.babelbub.core.http

import app.babelbub.translate.TranslationPrompt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

/** A provider call failed. [message] is plain text, ready to show the user as is. */
class ProviderException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Turns provider error replies into short, readable messages. */
internal object ProviderErrors {

    private const val MAX_DETAIL = 300

    fun http(code: Int, body: String): ProviderException {
        val detail = detailIn(body)
        val text = when {
            detail != null -> "Provider error (HTTP $code): $detail"
            else -> "Provider error (HTTP $code). ${hint(code)}".trimEnd()
        }
        return ProviderException(text)
    }

    /** What to check when the provider said nothing useful. */
    private fun hint(code: Int): String = when (code) {
        401, 403 -> "Check your API key."
        404 -> "Check the base URL and model name."
        408, 504 -> "The provider took too long. Try again."
        429 -> "Rate limit or quota reached. Try again later."
        in 500..599 -> "The provider is having trouble. Try again later."
        else -> ""
    }

    /** The provider's own error message in a reply [body], if it has one. */
    fun detailIn(body: String): String? {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return null
        val element = runCatching { TranslationPrompt.json.parseToJsonElement(trimmed) }.getOrNull()
        if (element == null) {
            // Plain-text errors are worth showing; HTML error pages are not.
            return trimmed.takeUnless { it.startsWith("<") }?.let(::clip)
        }
        return messageIn(element)?.let(::clip)
    }

    /**
     * Finds the message in the error shapes providers use:
     * OpenAI / Anthropic / Gemini `{"error":{"message":…}}`, Ollama `{"error":"…"}`,
     * others `{"message":…}` or `{"detail":…}`, and Gemini's occasional `[{"error":…}]`.
     */
    fun messageIn(element: JsonElement): String? = when (element) {
        is JsonArray -> element.firstNotNullOfOrNull(::messageIn)
        is JsonObject -> sequenceOf("error", "message", "detail", "error_description", "msg")
            .mapNotNull { key -> element[key]?.let(::messageIn) }
            .firstOrNull()
        JsonNull -> null
        is JsonPrimitive -> element.content.takeIf { element.isString && it.isNotBlank() }
    }

    private fun clip(text: String): String {
        val oneLine = text.replace(Regex("\\s+"), " ").trim()
        return if (oneLine.length <= MAX_DETAIL) oneLine else oneLine.take(MAX_DETAIL) + "…"
    }
}
