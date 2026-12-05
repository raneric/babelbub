package app.tapslate.layout

import app.tapslate.translate.TextSegment
import kotlin.math.abs

/** One line of text as OCR read it. */
data class OcrLine(val text: String, val box: Box)

/**
 * Groups OCR lines into paragraphs before translating.
 *
 * Translating line by line squeezes each translation into one line's box and hands the
 * model half sentences. A paragraph gives the model whole sentences (better translations,
 * for cloud and on-device providers alike) and gives the overlay a bigger box to fill.
 *
 * Two lines belong to the same paragraph when the second sits right below the first, at a
 * similar text size, and lines up with it (same left edge, same centre, or mostly the same
 * span). Lines are matched on geometry only, so it works whether OCR split the text into
 * one block per line (common in chat apps) or into large blocks.
 */
object ParagraphMerger {
    /** Lines whose heights differ by more than this ratio are different text sizes. */
    internal const val MAX_HEIGHT_RATIO = 1.35

    /** Largest gap between two lines of one paragraph, in line heights. */
    internal const val MAX_GAP = 0.8

    /** Most two lines of one paragraph may overlap vertically, in line heights. */
    internal const val MAX_OVERLAP = 0.3

    /** Fraction of the narrower line's width that must overlap for "mostly the same span". */
    internal const val MIN_SPAN_OVERLAP = 0.6

    /**
     * @param joinsWithoutSpace join lines without a space (Chinese, Japanese)
     * @return paragraphs in reading order (top to bottom, then left to right), ids from 0
     */
    fun merge(lines: List<OcrLine>, joinsWithoutSpace: Boolean): List<TextSegment> {
        val paragraphs = mutableListOf<MutableList<OcrLine>>()
        lines
            .filter { it.text.isNotBlank() && it.box.height > 0 }
            .sortedWith(compareBy({ it.box.top }, { it.box.left }))
            .forEach { line ->
                val target = paragraphs
                    .filter { continues(it.last(), line) }
                    .minByOrNull { line.box.top - it.last().box.bottom }
                if (target != null) target += line else paragraphs += mutableListOf(line)
            }

        return paragraphs
            .sortedWith(compareBy({ it.first().box.top }, { it.first().box.left }))
            .mapIndexed { index, group ->
                TextSegment(
                    id = index,
                    text = join(group.map { it.text.trim() }, joinsWithoutSpace),
                    bounds = group.map { it.box }.reduce(Box::union),
                    lineHeight = group.map { it.box.height }.average().toInt(),
                )
            }
    }

    /** Whether [next] continues the paragraph whose last line is [prev]. */
    internal fun continues(prev: OcrLine, next: OcrLine): Boolean {
        val a = prev.box
        val b = next.box
        val small = minOf(a.height, b.height).toDouble()
        val large = maxOf(a.height, b.height).toDouble()
        if (large / small > MAX_HEIGHT_RATIO) return false

        val lineHeight = (a.height + b.height) / 2.0
        val gap = b.top - a.bottom
        if (gap > MAX_GAP * lineHeight || gap < -MAX_OVERLAP * lineHeight) return false

        val overlap = minOf(a.right, b.right) - maxOf(a.left, b.left)
        if (overlap <= 0) return false
        val sameLeft = abs(a.left - b.left) <= lineHeight
        val sameCenter = abs(a.centerX - b.centerX) <= lineHeight
        val sameSpan = overlap >= MIN_SPAN_OVERLAP * minOf(a.width, b.width)
        return sameLeft || sameCenter || sameSpan
    }

    internal fun join(lines: List<String>, joinsWithoutSpace: Boolean): String =
        lines.reduce { acc, line ->
            when {
                joinsWithoutSpace -> acc + line
                // "transla-" + "tion" → "translation"
                acc.length > 1 && acc.endsWith('-') && acc[acc.length - 2].isLetter() &&
                    line.firstOrNull()?.isLowerCase() == true -> acc.dropLast(1) + line
                else -> "$acc $line"
            }
        }
}
