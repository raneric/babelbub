package app.babelbub.price

import app.babelbub.layout.Box
import app.babelbub.layout.OcrLine

/**
 * Finds prices in OCR text, on the phone, with no AI: shopping screens are full of numbers
 * that aren't prices (sales counts, sizes, dates, countdowns, discounts in %), and the rule
 * that keeps them out is simple: an amount is a price only when it carries a currency
 * marker (¥, ￥, 元, RMB) or follows a price word (券后, 原价, 到手价…).
 *
 * Works on raw OCR lines, before [app.babelbub.layout.ParagraphMerger]: shops draw the "¥"
 * smaller than the digits, which the paragraph merger would split apart. Pieces of one
 * price that OCR read as separate lines on the same row ("¥" + "329", "329" + ".90") are
 * joined first.
 *
 * Amounts shown in another currency (Taobao's "约$49.71") are reported as [ForeignAmount]s
 * and never treated as prices.
 */
object PriceParser {

    fun scan(lines: List<OcrLine>): PriceScan {
        val prices = mutableListOf<DetectedPrice>()
        val foreign = mutableListOf<ForeignAmount>()
        for (line in joinRows(lines)) {
            val (p, f) = scanLine(line)
            prices += p
            foreign += f
        }
        return PriceScan(prices, foreign)
    }

    // region Patterns

    private const val NUM = """(?:\d{1,3}(?:,\d{3})+|\d+)(?:\s?\.\s?\d+)?"""
    private const val AMT = """$NUM(?:\s?万)?"""
    private const val RANGE = """(?:\s*(?:-|至|到)\s*(?:¥\s*)?($AMT))?"""
    private const val QI = """(\s*起)?"""

    /** Units that make a number something other than a price: "2件", "15%", "6年". */
    private const val NOT_PRICE_AFTER = """(?![\d%件个人份年月日天号折倍])"""

    /** "¥329", "¥29-59", "¥329起", "RMB 99". "Y" is how OCR sometimes reads a small "¥". */
    private val markerFirst = Regex("""(¥|RMB|CNY|(?<![A-Za-z\d])Y)\s*($AMT)$RANGE$QI""")

    /** "59元", "29-59元起", "5块". */
    private val markerLast = Regex("""(?<![\d.,¥])($AMT)(?:\s*-\s*($AMT))?\s*(?:元|块)$QI""")

    /** "券后19.9", "原价 388": a price word followed directly by a number. */
    private val keywordFirst = Regex(
        """(券后价?|到手价?|原价|优惠后|优惠前|折后价?|活动价|现价|售价)\s*:?\s*($AMT)$RANGE$QI$NOT_PRICE_AFTER""",
    )

    /** "约$49.71", "US$ 12", "约 EUR 5": an amount already in another currency. */
    private val foreignSymbol = Regex("""(?:[约約]\s*)?(US\$|HK\$|NT\$|S\$|A\$|C\$|\$|€|£|₩|₹)\s*($NUM)(?:\s*-\s*$NUM)?""")
    private val foreignCode = Regex("""[约約]\s*([A-Z]{3})\s*($NUM)(?:\s*-\s*$NUM)?""")

    private val SYMBOL_CURRENCY = mapOf(
        "$" to "USD", "US$" to "USD", "HK$" to "HKD", "NT$" to "TWD", "S$" to "SGD",
        "A$" to "AUD", "C$" to "CAD", "€" to "EUR", "£" to "GBP", "₩" to "KRW", "₹" to "INR",
    )

    private val ORIGINAL_WORDS = listOf("优惠前", "原价", "划线价", "日常价", "专柜价", "吊牌价")
    private val SAVING_WORDS = listOf("省", "减", "降")
    private val CURRENT_WORDS = listOf("券后", "到手", "优惠后", "折后", "现价", "活动价", "售价")
    private const val SEPARATORS = "|｜/"

    /** How far back, in characters, the words that say what a price is are looked for. */
    private const val CONTEXT_CHARS = 8

    private const val MAX_AMOUNT = 1e9

    // endregion

    private class Match(val start: Int, val end: Int, val price: DetectedPriceDraft?, val foreign: String?)

    private class DetectedPriceDraft(val min: Double, val max: Double?, val from: Boolean, val keyword: String?)

    /**
     * Whether [text] is nothing but prices or amounts in other currencies ("¥726",
     * "¥329起", "約$49.71"): there's nothing in it to translate.
     */
    fun isPriceOnly(text: String): Boolean {
        val normalized = normalize(text)
        val kept = matches(normalized)
        // A price word ("原价 388") is worth translating.
        if (kept.isEmpty() || kept.any { it.price?.keyword != null }) return false
        val rest = StringBuilder()
        var copied = 0
        for (m in kept) {
            rest.append(normalized, copied, m.start)
            copied = m.end
        }
        rest.append(normalized, copied, normalized.length)
        return rest.all { it.isWhitespace() || it in PRICE_ONLY_FILLER }
    }

    /** What may sit around prices in a price-only text: separators, "+", brackets. */
    private const val PRICE_ONLY_FILLER = "|｜/,.:;+()（）[]【】-"

    internal fun scanLine(line: OcrLine): Pair<List<DetectedPrice>, List<ForeignAmount>> {
        val text = normalize(line.text)
        val kept = matches(text)

        val prices = mutableListOf<DetectedPrice>()
        val foreign = mutableListOf<ForeignAmount>()
        var contextStart = 0
        for (m in kept) {
            val box = subBox(line, text, m.start, m.end)
            if (m.foreign != null) {
                foreign += ForeignAmount(m.foreign, box)
            } else if (m.price != null) {
                val before = text.substring(contextStart, m.start)
                val sep = before.indexOfLast { it in SEPARATORS }
                val context = before.substring(sep + 1).takeLast(CONTEXT_CHARS) + m.price.keyword.orEmpty()
                prices += DetectedPrice(m.price.min, m.price.max, m.price.from, kindOf(context), box, line.box.height)
            }
            contextStart = m.end
        }
        return prices to foreign
    }

    /** Every price and foreign amount in normalized [text], left to right, not overlapping. */
    private fun matches(text: String): List<Match> {
        val candidates = mutableListOf<Match>()

        foreignSymbol.findAll(text).forEach { m ->
            SYMBOL_CURRENCY[m.groupValues[1]]?.let { candidates += Match(m.range.first, m.range.last + 1, null, it) }
        }
        foreignCode.findAll(text).forEach { m ->
            val code = m.groupValues[1]
            if (code != "RMB" && code != "CNY") candidates += Match(m.range.first, m.range.last + 1, null, code)
        }
        markerFirst.findAll(text).forEach { m ->
            val marker = m.groupValues[1]
            val end = m.range.last + 1
            if (marker == "Y" && !plausibleY(m.groupValues[2], text.getOrNull(end))) return@forEach
            draft(m.groupValues[2], m.groupValues[3], m.groupValues[4], null)
                ?.let { candidates += Match(m.range.first, end, it, null) }
        }
        markerLast.findAll(text).forEach { m ->
            draft(m.groupValues[1], m.groupValues[2], m.groupValues[3], null)
                ?.let { candidates += Match(m.range.first, m.range.last + 1, it, null) }
        }
        keywordFirst.findAll(text).forEach { m ->
            draft(m.groupValues[2], m.groupValues[3], m.groupValues[4], m.groupValues[1])
                ?.let { candidates += Match(m.range.first, m.range.last + 1, it, null) }
        }

        // Leftmost first, longest first at the same start; drop anything overlapping a kept match.
        val kept = mutableListOf<Match>()
        candidates.sortedWith(compareBy<Match> { it.start }.thenByDescending { it.end - it.start })
            .forEach { c -> if (kept.none { c.start < it.end && it.start < c.end }) kept += c }
        kept.sortBy { it.start }
        return kept
    }

    /** The kind named by the price word closest to the price: in "满300减30 到手¥199", 到手 wins. */
    internal fun kindOf(context: String): PriceKind {
        fun lastOf(words: List<String>) = words.maxOf { word -> context.lastIndexOf(word).let { if (it < 0) -1 else it + word.length } }
        val original = lastOf(ORIGINAL_WORDS)
        val saving = lastOf(SAVING_WORDS)
        val current = lastOf(CURRENT_WORDS)
        return when {
            original > maxOf(saving, current) -> PriceKind.ORIGINAL
            saving > current -> PriceKind.SAVING
            else -> PriceKind.CURRENT
        }
    }

    private fun draft(amount: String, rangeEnd: String, qi: String, keyword: String?): DetectedPriceDraft? {
        val min = parseAmount(amount) ?: return null
        val max = rangeEnd.takeIf { it.isNotEmpty() }?.let(::parseAmount)?.takeIf { it > min }
        return DetectedPriceDraft(min, max, qi.isNotBlank(), keyword)
    }

    /** A lone "Y" is a price marker only before a real-looking amount: not "Y2K" or "Y7". */
    private fun plausibleY(amount: String, next: Char?): Boolean =
        (next == null || !next.isLetter()) && (amount.count { it.isDigit() } >= 2 || '.' in amount)

    /** "1,299.00" → 1299.0, "1.2万" → 12000.0, "39 .90" → 39.9. */
    internal fun parseAmount(raw: String): Double? {
        val compact = raw.filterNot { it.isWhitespace() || it == ',' }
        val tenThousands = compact.endsWith('万')
        val value = compact.removeSuffix("万").toDoubleOrNull() ?: return null
        val amount = if (tenThousands) value * 10_000 else value
        return amount.takeIf { it > 0 && it < MAX_AMOUNT }
    }

    /** Full-width forms to ASCII, one character for one, so positions still match the OCR text. */
    internal fun normalize(text: String): String = buildString(text.length) {
        for (c in text) {
            append(
                when (c) {
                    '￥' -> '¥'
                    in '０'..'９' -> '0' + (c - '０')
                    '．' -> '.'
                    '，' -> ','
                    '：' -> ':'
                    '＄' -> '$'
                    '～', '~', '－', '–', '—', '〜' -> '-'
                    else -> c
                },
            )
        }
    }

    // region Geometry

    /**
     * Where characters [start] until [end] of [text] are inside [line]'s box. OCR gives one box
     * per line, so this estimates from character widths: CJK characters are about twice as
     * wide as digits and Latin letters.
     */
    internal fun subBox(line: OcrLine, text: String, start: Int, end: Int): Box {
        val weights = text.map(::charWeight)
        val total = weights.sum().takeIf { it > 0 } ?: return line.box
        val before = weights.take(start).sum()
        val inside = weights.subList(start, end).sum()
        val w = line.box.width
        val left = line.box.left + (w * before / total).toInt()
        val right = line.box.left + (w * (before + inside) / total).toInt()
        return Box(left, line.box.top, maxOf(right, left + 1), line.box.bottom)
    }

    private fun charWeight(c: Char): Double = when {
        c.isWhitespace() -> 0.3
        c.code >= 0x2E80 -> 1.0
        else -> 0.55
    }

    /**
     * Joins OCR lines on the same row that are pieces of one price: a line ending in "¥"
     * or a price word with the number to its right, or a number with ".90", "元" or "起"
     * read as a separate line.
     */
    internal fun joinRows(lines: List<OcrLine>): List<OcrLine> {
        val rows = lines.filter { it.text.isNotBlank() && it.box.height > 0 }.toMutableList()
        var merged = true
        while (merged) {
            merged = false
            loop@ for (i in rows.indices) {
                for (j in rows.indices) {
                    if (i == j || !piecesOfOnePrice(rows[i], rows[j])) continue
                    val a = rows[i]
                    val b = rows[j]
                    val joined = OcrLine(a.text.trimEnd() + b.text.trimStart(), a.box.union(b.box))
                    rows[i] = joined
                    rows.removeAt(j)
                    merged = true
                    break@loop
                }
            }
        }
        return rows
    }

    private val endsLikePriceStart = Regex("""(?:[¥￥]|RMB|券后价?|到手价?|原价|优惠后|优惠前)\s*$""")
    private val startsLikePriceEnd = Regex("""^\s*(?:[.．]\s*\d|元|起|万)""")

    /** Whether [b] sits right after [a] on the same row and continues a price [a] started. */
    private fun piecesOfOnePrice(a: OcrLine, b: OcrLine): Boolean {
        val tall = maxOf(a.box.height, b.box.height)
        val short = minOf(a.box.height, b.box.height)
        val gap = b.box.left - a.box.right
        if (gap < -short / 2 || gap > tall) return false
        val overlap = minOf(a.box.bottom, b.box.bottom) - maxOf(a.box.top, b.box.top)
        if (overlap < short / 2) return false
        val first = a.text
        val second = b.text
        return (endsLikePriceStart.containsMatchIn(first) && second.trimStart().firstOrNull()?.isDigit() == true) ||
            (first.trimEnd().lastOrNull()?.isDigit() == true && startsLikePriceEnd.containsMatchIn(second))
    }

    // endregion
}
