package app.babelbub.price

import app.babelbub.layout.Box
import app.babelbub.layout.OcrLine
import app.babelbub.price.rates.RateTable
import app.babelbub.settings.PriceSettings
import java.util.Locale
import kotlin.math.abs

/**
 * A converted price, shown right after the original in the translated text ([PriceAnnotator]).
 *
 * @param text the conversion, e.g. "≈ 483,500 Ar+"
 * @param original the price as found, e.g. "¥699+": shown with [text] when the translation
 *   doesn't contain the amount
 * @param min the original amount (low end of a range), used to find it in the translation
 * @param max the high end of a range, or null
 * @param anchor where the original price is on screen
 */
data class PriceChip(
    val text: String,
    val kind: PriceKind,
    val anchor: Box,
    val lineHeight: Int,
    val original: String = "",
    val min: Double = 0.0,
    val max: Double? = null,
)

/**
 * @param ratesMissing prices were found but no exchange rates were ever downloaded
 */
data class PriceOutcome(val chips: List<PriceChip>, val ratesMissing: Boolean = false) {
    companion object {
        val NONE = PriceOutcome(emptyList())
    }
}

/**
 * Finds the prices in a screen's OCR lines and converts them into the user's currency.
 * Never touches the network: [rates] returns the last saved rates.
 */
class PriceConverter(
    private val rates: suspend () -> RateTable?,
    private val locale: () -> Locale = Locale::getDefault,
) {
    /** @param sourceCurrency the currency the screen's prices are in, e.g. "CNY" */
    suspend fun convert(lines: List<OcrLine>, settings: PriceSettings, sourceCurrency: String): PriceOutcome {
        if (!settings.enabled) return PriceOutcome.NONE
        val target = settings.targetCurrency(locale())
        if (target == sourceCurrency) return PriceOutcome.NONE

        val scan = PriceParser.scan(lines)
        if (scan.prices.isEmpty()) return PriceOutcome.NONE
        val rate = rates()?.rate(sourceCurrency, target) ?: return PriceOutcome(emptyList(), ratesMissing = true)

        val formatter = PriceFormatter(locale())
        val alreadyShown = scan.foreign.filter { it.currency == target }
        val chips = scan.prices
            .filterNot { price -> alreadyShown.any { isConversionOf(it.box, price) } }
            .map { price ->
                PriceChip(
                    text = formatter.format(price.min * rate, price.max?.times(rate), price.from, target),
                    kind = price.kind,
                    anchor = price.box,
                    lineHeight = price.lineHeight,
                    original = formatter.plain(price.min, price.max, price.from, sourceCurrency),
                    min = price.min,
                    max = price.max,
                )
            }
        return PriceOutcome(chips)
    }

    /**
     * Whether an amount the app shows in the user's currency (Taobao's "约$49.71") belongs to
     * [price]: right of it on the same row, or just below it, near its left edge.
     */
    internal fun isConversionOf(foreign: Box, price: DetectedPrice): Boolean {
        val p = price.box
        val h = maxOf(price.lineHeight, foreign.height)
        val sameRow = foreign.overlapsVertically(p) && foreign.left >= p.left && foreign.left - p.right <= 3 * h
        val below = foreign.top >= p.top && foreign.top - p.bottom <= 2 * h &&
            (foreign.overlapsHorizontally(p) || abs(foreign.left - p.left) <= 2 * h)
        return sameRow || below
    }
}
