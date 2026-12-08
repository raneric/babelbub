package app.babelbub.price

import app.babelbub.translate.TextSegment
import kotlin.math.abs

/** A converted price inside a label's text, drawn highlighted: [start] until [end]. */
data class PriceHighlight(val start: Int, val end: Int, val kind: PriceKind)

/** A label's text with its converted prices written in. */
data class AnnotatedText(val text: String, val highlights: List<PriceHighlight> = emptyList())

/**
 * Writes each converted price into the label of the paragraph it was found in, right after
 * the same amount in the translation: "after ¥699 ≈ 483,500 Ar+ | before ¥823 ≈ 569,300 Ar+".
 * The conversion then sits next to the price it converts, in the text people read, instead
 * of in a separate tag that has to be matched to a price by position.
 *
 * When the translation doesn't contain the amount (the model rewrote it, or the
 * paragraph wasn't translated), the original price and its conversion are added at the end
 * of the label: "¥16.46+ ≈ 11,386 Ar+".
 */
object PriceAnnotator {

    /**
     * @return the text to draw for each segment that has a translation or a price, by id.
     *   A segment with prices but no translation shows its original text.
     */
    fun annotate(
        segments: List<TextSegment>,
        translations: Map<Int, String>,
        chips: List<PriceChip>,
    ): Map<Int, AnnotatedText> {
        val bySegment = chips.groupBy { chip -> segmentOf(chip, segments)?.id }
        val result = LinkedHashMap<Int, AnnotatedText>()
        for (segment in segments) {
            val translation = translations[segment.id]?.takeIf { it.isNotBlank() }
            val own = bySegment[segment.id].orEmpty()
            when {
                own.isNotEmpty() -> result[segment.id] = annotate(translation ?: segment.text, own)
                translation != null -> result[segment.id] = AnnotatedText(translation)
            }
        }
        return result
    }

    /** Writes [chips] into [text], in reading order. */
    internal fun annotate(text: String, chips: List<PriceChip>): AnnotatedText {
        val numbers = numberPattern.findAll(text).toList()
        val used = BooleanArray(numbers.size)
        // Where each chip goes in [text]; null: not found, appended at the end.
        val insertions = mutableListOf<Pair<Int, PriceChip>>()
        val unmatched = mutableListOf<PriceChip>()
        for (chip in chips.sortedWith(compareBy({ it.anchor.top }, { it.anchor.left }))) {
            val at = findAmount(text, numbers, used, chip)
            if (at != null) insertions += at to chip else unmatched += chip
        }

        val out = StringBuilder()
        val highlights = mutableListOf<PriceHighlight>()
        var copied = 0
        for ((at, chip) in insertions.sortedBy { it.first }) {
            out.append(text, copied, at).append(' ')
            highlights += PriceHighlight(out.length, out.length + chip.text.length, chip.kind)
            out.append(chip.text)
            copied = at
        }
        out.append(text, copied, text.length)
        for (chip in unmatched) {
            out.append(' ')
            val shown = "${chip.original} ${chip.text}".trim()
            highlights += PriceHighlight(out.length, out.length + shown.length, chip.kind)
            out.append(shown)
        }
        return AnnotatedText(out.toString(), highlights)
    }

    /** "699", "1,299", "1 299.00", "16.46"; not the "15" of "15%". */
    private val numberPattern = Regex("""(?<![\d.])(?:\d{1,3}(?:[,   ]\d{3})+|\d+)(?:\.\d+)?(?![\d%])""")

    /** A currency word right after the amount stays with it: "124 yuan ≈ 85,773 Ar". */
    private val currencyWord = Regex("""^\s?(?:yuan|Yuan|RMB|CNY|元|块)""")

    /**
     * The position right after [chip]'s amount in [text] (after the high end for a range,
     * after a currency word that follows it), using each number once; null if not found.
     */
    private fun findAmount(text: String, numbers: List<MatchResult>, used: BooleanArray, chip: PriceChip): Int? {
        val i = numbers.indices.firstOrNull { !used[it] && same(numbers[it].value, chip.min) } ?: return null
        used[i] = true
        var end = numbers[i].range.last + 1
        val max = chip.max
        if (max != null) {
            val j = i + 1
            if (j < numbers.size && !used[j] && same(numbers[j].value, max) && numbers[j].range.first - end <= RANGE_GAP) {
                used[j] = true
                end = numbers[j].range.last + 1
            }
        }
        currencyWord.find(text.substring(end))?.let { end += it.value.length }
        return end
    }

    private fun same(number: String, amount: Double): Boolean {
        val value = number.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: return false
        return abs(value - amount) < 0.005
    }

    /** Most characters between the two ends of a range: "29-59", "29 to ¥59". */
    private const val RANGE_GAP = 6

    /**
     * The segment whose box holds the price's centre (the smallest one if several do),
     * else the nearest one.
     */
    private fun segmentOf(chip: PriceChip, segments: List<TextSegment>): TextSegment? {
        val x = chip.anchor.centerX
        val y = chip.anchor.centerY
        return segments
            .filter { x in it.bounds.left..it.bounds.right && y in it.bounds.top..it.bounds.bottom }
            .minByOrNull { it.bounds.width.toLong() * it.bounds.height }
            ?: segments.minByOrNull {
                val dx = (x - it.bounds.centerX).toLong()
                val dy = (y - it.bounds.centerY).toLong()
                dx * dx + dy * dy
            }
    }
}
