package app.tapslate.layout

import app.tapslate.translate.TextSegment

/** Measures text for [LabelLayout]. On the phone it's backed by `StaticLayout`; tests use a fake. */
interface TextMeasurer {
    /** Width of [text] on one line at [textPx]. */
    fun width(text: String, textPx: Float): Float

    /** Height of [text] wrapped to [width] at [textPx]. */
    fun height(text: String, textPx: Float, width: Int): Int
}

/** Where to draw one translation, and how big. */
data class Label(val id: Int, val text: String, val box: Box, val textPx: Float)

/**
 * Decides where each translation goes and at what text size.
 *
 * Each label starts on its source text, at a size matched to the source text's line height.
 * When the translation doesn't fit, the label first grows into free space around it (to the
 * side for single lines, downward then upward for paragraphs), stopping at other text and
 * at labels already placed. Only when there's no room left does the text shrink, and never
 * below [minTextPx]: past that the label overlaps its neighbours rather than become unreadable.
 *
 * @param screen the area labels may use
 * @param pad space between a label's edge and its text, on every side
 * @param stepPx how much to shrink the text per attempt
 */
class LabelLayout(
    private val screen: Box,
    private val measurer: TextMeasurer,
    private val minTextPx: Float,
    private val maxTextPx: Float,
    private val pad: Int,
    private val stepPx: Float,
) {
    init {
        require(minTextPx in 1f..maxTextPx) { "minTextPx must be between 1 and maxTextPx" }
        require(stepPx > 0f) { "stepPx must be positive" }
    }

    /** Places the segments that have a translation, in reading order. */
    fun place(segments: List<TextSegment>, translations: Map<Int, String>): List<Label> {
        val todo = segments.filter { !translations[it.id].isNullOrBlank() }
            .sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
        val placed = mutableListOf<Label>()
        todo.forEachIndexed { index, segment ->
            // Text not placed yet is kept clear by its source box; placed labels by their own box.
            val obstacles = todo.drop(index + 1).map { it.bounds.inflate(pad) } + placed.map { it.box }
            placed += place(segment, translations.getValue(segment.id), obstacles)
        }
        return placed
    }

    internal fun targetTextPx(lineHeight: Int): Float =
        (lineHeight * TEXT_PER_LINE_HEIGHT).coerceIn(minTextPx, maxTextPx)

    private fun place(segment: TextSegment, text: String, obstacles: List<Box>): Label {
        val start = segment.bounds.inflate(pad).clampTo(screen)
        val singleLine = segment.bounds.height < segment.lineHeight * 1.6

        var size = targetTextPx(segment.lineHeight)
        while (true) {
            val wide = wideSpan(start, text, size, obstacles)
            val spans = if (singleLine) listOf(wide, start) else listOf(start, wide)
            for (span in spans.distinct()) {
                fitVertically(span, text, size, obstacles)?.let { return Label(segment.id, text, it, size) }
            }
            if (size <= minTextPx) break
            size = maxOf(minTextPx, size - stepPx)
        }

        // No room even at the smallest readable size: stay readable and overlap instead.
        val span = wideSpan(start, text, minTextPx, obstacles)
        val box = Box(span.left, span.top, span.right, span.top + needHeight(text, minTextPx, span.width))
        return Label(segment.id, text, box.fitInside(screen), minTextPx)
    }

    /**
     * The span [start] can widen to on its own rows: as wide as [text] on one line, but no
     * further than the free space between its neighbours. Keeps [start]'s rows.
     */
    private fun wideSpan(start: Box, text: String, size: Float, obstacles: List<Box>): Box {
        // A neighbour that already touches the source box still stops growth on its side.
        val row = obstacles.filter { it.overlapsVertically(start) }
        val leftLimit = row.filter { it.centerX < start.centerX }
            .maxOfOrNull { minOf(it.right, start.left) } ?: screen.left
        val rightLimit = row.filter { it.centerX >= start.centerX }
            .minOfOrNull { maxOf(it.left, start.right) } ?: screen.right
        val wanted = measurer.width(text, size).toInt() + 1 + pad * 2
        val width = wanted.coerceIn(start.width, rightLimit - leftLimit)
        // Grow to the right first (reading direction), then to the left if the right is full.
        val left = start.left.coerceAtMost(rightLimit - width).coerceAtLeast(leftLimit)
        return Box(left, start.top, left + width, start.bottom)
    }

    /** [span] made tall enough for [text], growing down then up into free space; null if it can't. */
    private fun fitVertically(span: Box, text: String, size: Float, obstacles: List<Box>): Box? {
        val need = needHeight(text, size, span.width)
        if (need <= span.height) return span
        // Neighbours on the span's own rows were dealt with by [wideSpan], or can't be avoided.
        val column = obstacles.filter { it.overlapsHorizontally(span) && !it.overlapsVertically(span) }
        val floor = column.filter { it.top >= span.bottom }.minOfOrNull { it.top } ?: screen.bottom
        val ceiling = column.filter { it.bottom <= span.top }.maxOfOrNull { it.bottom } ?: screen.top
        val bottom = minOf(span.top + need, floor)
        val top = maxOf(ceiling, bottom - need)
        return if (bottom - top >= need) Box(span.left, top, span.right, bottom) else null
    }

    private fun needHeight(text: String, size: Float, boxWidth: Int): Int =
        measurer.height(text, size, (boxWidth - pad * 2).coerceAtLeast(1)) + pad * 2

    companion object {
        /** Text size for a given OCR line height. OCR line boxes hug the glyphs, so a bit under 1. */
        internal const val TEXT_PER_LINE_HEIGHT = 0.85f
    }
}
