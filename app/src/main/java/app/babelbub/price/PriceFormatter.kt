package app.babelbub.price

import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Writes a converted price for a chip: "≈ 225,000 Ar", "≈ $49.71", "≈ €3.80–7.60", "≈ 225,000 Ar+".
 *
 * Rounded to what's useful at a glance: cents only below 100, whole units up to 100,000,
 * and the nearest 100 above (an ariary price of 4,512,345 is shown as 4,512,300).
 * Digit grouping follows [locale].
 */
class PriceFormatter(private val locale: Locale = Locale.getDefault()) {

    private class Symbol(val text: String, val before: Boolean)

    fun format(min: Double, max: Double?, from: Boolean, currency: String): String =
        "≈ " + plain(min, max, from, currency)

    /** The amount without "≈", e.g. "¥699+" for the original price. */
    fun plain(min: Double, max: Double?, from: Boolean, currency: String): String {
        val symbol = SYMBOLS[currency] ?: Symbol(currency, before = false)
        val amount = if (max != null) "${number(min)}–${number(max)}" else number(min)
        val withSymbol = if (symbol.before) symbol.text + amount else "$amount ${symbol.text}"
        return withSymbol + if (from) "+" else ""
    }

    internal fun number(value: Double): String {
        val format = NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = true
            roundingMode = RoundingMode.HALF_UP
        }
        return when {
            value >= 100_000 -> {
                format.maximumFractionDigits = 0
                format.format(Math.round(value / 100.0) * 100.0)
            }
            value >= 100 -> {
                format.maximumFractionDigits = 0
                format.format(value)
            }
            else -> {
                format.minimumFractionDigits = 2
                format.maximumFractionDigits = 2
                format.format(value)
            }
        }
    }

    private companion object {
        /** Short symbols people expect. Any other currency is shown with its code: "12.50 XOF". */
        val SYMBOLS = mapOf(
            "USD" to Symbol("$", before = true),
            "EUR" to Symbol("€", before = true),
            "GBP" to Symbol("£", before = true),
            "JPY" to Symbol("JP¥", before = true),
            "CNY" to Symbol("¥", before = true),
            "KRW" to Symbol("₩", before = true),
            "INR" to Symbol("₹", before = true),
            "HKD" to Symbol("HK$", before = true),
            "AUD" to Symbol("A$", before = true),
            "CAD" to Symbol("C$", before = true),
            "SGD" to Symbol("S$", before = true),
            "MGA" to Symbol("Ar", before = false),
        )
    }
}
