package app.babelbub.price

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PriceFormatterTest {
    private val us = PriceFormatter(Locale.US)

    @Test
    fun roundingSteps() {
        assertEquals("≈ 225,000 Ar", us.format(225_012.6, null, false, "MGA"))
        assertEquals("≈ 4,512,300 Ar", us.format(4_512_345.0, null, false, "MGA"))
        assertEquals("≈ 7,512 Ar", us.format(7_512.4, null, false, "MGA"))
        assertEquals("≈ $49.71", us.format(49.7149, null, false, "USD"))
        assertEquals("≈ $150", us.format(150.4, null, false, "USD"))
    }

    @Test
    fun rangesAndFrom() {
        assertEquals("≈ €3.80–7.60", us.format(3.8, 7.6, false, "EUR"))
        assertEquals("≈ 225,000 Ar+", us.format(225_012.6, null, true, "MGA"))
    }

    @Test
    fun unknownCurrencyUsesItsCode() {
        assertEquals("≈ 12.50 XOF", us.format(12.5, null, false, "XOF"))
    }

    @Test
    fun groupingFollowsTheLocale() {
        val fr = PriceFormatter(Locale.FRANCE).format(225_012.6, null, false, "MGA")
        // French groups with a (narrow) no-break space.
        assertEquals("≈ 225 000 Ar", fr.replace(' ', ' '))
    }
}
