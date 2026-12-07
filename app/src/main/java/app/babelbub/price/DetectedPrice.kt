package app.babelbub.price

import app.babelbub.layout.Box

/** What a price on screen means, read from the words around it. */
enum class PriceKind {
    /** The price you pay: plain, 券后 (after coupon), 优惠后 (after discount)… */
    CURRENT,

    /** The price before discount: 优惠前, 原价… Shown more quietly. */
    ORIGINAL,

    /** An amount saved: 省59元, 立减141元… */
    SAVING,
}

/**
 * A price found in the OCR text, in the screen's currency.
 *
 * @param min the price, or the low end of a range ("¥29-59")
 * @param max the high end of a range, or null
 * @param from "起": the cheapest option, others cost more
 * @param box where the price is on screen (estimated within its OCR line)
 * @param lineHeight height of the OCR line it was read from
 */
data class DetectedPrice(
    val min: Double,
    val max: Double?,
    val from: Boolean,
    val kind: PriceKind,
    val box: Box,
    val lineHeight: Int,
)

/**
 * An amount the app itself already shows in another currency, like Taobao's "约$49.71".
 * Never converted; used to avoid repeating a conversion the app already shows.
 *
 * @param currency ISO 4217 code, e.g. "USD"
 */
data class ForeignAmount(val currency: String, val box: Box)

/** Everything [PriceParser] found on one screen. */
data class PriceScan(val prices: List<DetectedPrice>, val foreign: List<ForeignAmount>) {
    companion object {
        val EMPTY = PriceScan(emptyList(), emptyList())
    }
}
