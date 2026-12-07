package app.babelbub.settings

import java.util.Currency
import java.util.Locale

/**
 * "Prices": show prices found on screen in the user's own currency.
 *
 * Off by default: it's the one feature that contacts a service other than the user's
 * translation provider (a free exchange-rate API, sent nothing but a currency code).
 *
 * @param currency ISO 4217 code to convert into; "" means the phone's region currency
 */
data class PriceSettings(
    val enabled: Boolean = false,
    val currency: String = "",
) {
    /** The currency to convert into: the chosen one, else the phone region's, else US dollars. */
    fun targetCurrency(locale: Locale = Locale.getDefault()): String =
        currency.ifBlank { regionCurrency(locale) ?: "USD" }

    companion object {
        /** The currency of [locale]'s country, e.g. "MGA" for fr-MG; null if it has none. */
        fun regionCurrency(locale: Locale): String? =
            runCatching { Currency.getInstance(locale)?.currencyCode }.getOrNull()
    }
}
