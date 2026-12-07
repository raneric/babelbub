package app.babelbub.price.rates

import kotlinx.serialization.Serializable

/**
 * Exchange rates from one source at one time.
 *
 * @param base the currency the rates are quoted against, e.g. "CNY"
 * @param rates units of each currency for one [base], keyed by ISO 4217 code
 * @param fetchedAtMillis when the phone downloaded them
 * @param source which [RateSource] they came from, for the README's credit and debugging
 */
@Serializable
data class RateTable(
    val base: String,
    val rates: Map<String, Double>,
    val fetchedAtMillis: Long,
    val source: String,
) {
    /** How many [to] one [from] buys, or null if either currency is missing. */
    fun rate(from: String, to: String): Double? {
        if (from == to) return 1.0
        val perBaseFrom = if (from == base) 1.0 else rates[from] ?: return null
        val perBaseTo = if (to == base) 1.0 else rates[to] ?: return null
        if (perBaseFrom <= 0.0 || perBaseTo <= 0.0) return null
        return perBaseTo / perBaseFrom
    }
}
