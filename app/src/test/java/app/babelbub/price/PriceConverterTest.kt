package app.babelbub.price

import app.babelbub.layout.Box
import app.babelbub.layout.OcrLine
import app.babelbub.price.rates.RateTable
import app.babelbub.settings.PriceSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class PriceConverterTest {
    private val rates = RateTable("CNY", mapOf("MGA" to 625.0, "USD" to 0.151), 0L, "test")
    private val on = PriceSettings(enabled = true, currency = "MGA")

    private fun converter(table: RateTable? = rates) = PriceConverter(rates = { table }, locale = { Locale.US })

    /** The product page: "¥329 优惠后" with Taobao's own "約$49.71" just below. */
    private val productPage = listOf(
        OcrLine("¥329 优惠后", Box(20, 1320, 200, 1368)),
        OcrLine("約\$49.71", Box(20, 1372, 95, 1392)),
    )

    @Test
    fun convertsIntoTheChosenCurrency() = runTest {
        val out = converter().convert(productPage, on, "CNY")
        assertEquals(listOf("≈ 205,600 Ar"), out.chips.map { it.text })
        assertEquals("¥329", out.chips.single().original)
        assertEquals(329.0, out.chips.single().min, 0.0)
        assertFalse(out.ratesMissing)
    }

    @Test
    fun skipsAPriceTheAppAlreadyShowsInTheUsersCurrency() = runTest {
        val out = converter().convert(productPage, on.copy(currency = "USD"), "CNY")
        assertTrue(out.chips.isEmpty())
    }

    @Test
    fun offDoesNothing() = runTest {
        assertEquals(PriceOutcome.NONE, converter().convert(productPage, PriceSettings(enabled = false), "CNY"))
    }

    @Test
    fun sameCurrencyDoesNothing() = runTest {
        assertEquals(PriceOutcome.NONE, converter().convert(productPage, on.copy(currency = "CNY"), "CNY"))
    }

    @Test
    fun noRatesYet() = runTest {
        val out = converter(table = null).convert(productPage, on, "CNY")
        assertTrue(out.chips.isEmpty())
        assertTrue(out.ratesMissing)
    }

    @Test
    fun noPricesNeedsNoRates() = runTest {
        val out = converter(table = null).convert(listOf(OcrLine("100+人付款", Box(0, 0, 100, 20))), on, "CNY")
        assertEquals(PriceOutcome.NONE, out)
    }

    @Test
    fun keepsKindAndPosition() = runTest {
        val line = OcrLine("店铺优惠后¥329起 | 优惠前¥388起", Box(0, 1100, 600, 1160))
        val chips = converter().convert(listOf(line), on, "CNY").chips
        assertEquals(listOf(PriceKind.CURRENT, PriceKind.ORIGINAL), chips.map { it.kind })
        assertEquals("≈ 205,600 Ar+", chips[0].text)
        assertEquals("¥329+", chips[0].original)
        assertTrue(chips[0].anchor.right <= chips[1].anchor.left)
        assertEquals(60, chips[0].lineHeight)
    }
}
