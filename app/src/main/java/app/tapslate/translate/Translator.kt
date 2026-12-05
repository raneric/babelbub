package app.tapslate.translate

import android.graphics.Rect

/** One block of text found on screen, with where it was. */
data class TextSegment(val id: Int, val text: String, val bounds: Rect)

/**
 * Translates on-screen text. Created by a [app.tapslate.provider.TranslationProvider],
 * which passes in everything it needs, including the language to translate into.
 */
fun interface Translator {
    /** Returns translated text keyed by [TextSegment.id]. */
    suspend fun translate(segments: List<TextSegment>): Map<Int, String>
}
