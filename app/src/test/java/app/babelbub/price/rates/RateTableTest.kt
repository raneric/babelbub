package app.babelbub.price.rates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RateTableTest {
    private val table = RateTable("CNY", mapOf("USD" to 0.1385, "MGA" to 625.0, "JPY" to 21.0), 0L, "test")

    @Test
    fun fromBase() {
        assertEquals(625.0, table.rate("CNY", "MGA")!!, 1e-9)
    }

    @Test
    fun crossRates() {
        assertEquals(625.0 / 21.0, table.rate("JPY", "MGA")!!, 1e-9)
        assertEquals(1 / 0.1385, table.rate("USD", "CNY")!!, 1e-9)
    }

    @Test
    fun sameCurrencyAndMissing() {
        assertEquals(1.0, table.rate("XOF", "XOF")!!, 0.0)
        assertNull(table.rate("CNY", "XOF"))
    }

    @Test
    fun openErApiReply() {
        val body = """
            {"result":"success","provider":"https://www.exchangerate-api.com","time_last_update_unix":1765065601,
             "base_code":"CNY","rates":{"CNY":1,"USD":0.1405,"MGA":627.31,"EUR":0.1207}}
        """.trimIndent()
        val t = OpenErApiSource().parse(body, 42L)
        assertEquals("CNY", t.base)
        assertEquals(627.31, t.rates.getValue("MGA"), 1e-9)
        assertEquals(42L, t.fetchedAtMillis)
        assertEquals("open.er-api.com", t.source)
    }

    @Test
    fun openErApiError() {
        assertThrows(IllegalArgumentException::class.java) {
            OpenErApiSource().parse("""{"result":"error","error-type":"unsupported-code"}""", 0L)
        }
    }

    @Test
    fun currencyApiReply() {
        val body = """{"date":"2026-12-06","cny":{"usd":0.1405,"mga":627.3,"btc":0.0000015,"1inch":3.2,"eur":"x"}}"""
        val t = CurrencyApiSource().parse(body, 7L)
        assertEquals(627.3, t.rates.getValue("MGA"), 1e-9)
        assertEquals(setOf("USD", "MGA", "BTC"), t.rates.keys)
    }

    @Test
    fun currencyApiWithoutRates() {
        assertThrows(IllegalArgumentException::class.java) {
            CurrencyApiSource().parse("""{"date":"2026-12-06"}""", 0L)
        }
    }
}
