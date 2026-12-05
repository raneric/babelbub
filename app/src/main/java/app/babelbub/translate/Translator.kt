package app.babelbub.translate

import app.babelbub.layout.Box

/**
 * One paragraph of text found on screen, with where it was.
 *
 * @param lineHeight average height of its lines in pixels, a stand-in for the source text size
 */
data class TextSegment(val id: Int, val text: String, val bounds: Box, val lineHeight: Int = bounds.height)

/**
 * Translates on-screen text. Created by a [app.babelbub.provider.TranslationProvider],
 * which passes in everything it needs, including the language to translate into.
 */
fun interface Translator {
    /** Returns translated text keyed by [TextSegment.id]. */
    suspend fun translate(segments: List<TextSegment>): Map<Int, String>
}
