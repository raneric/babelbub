package app.babelbub.price

import app.babelbub.layout.Box
import app.babelbub.layout.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Texts come from Taobao screenshots (home feed, product page, SKU sheet), Dec 2026. */
class PriceParserTest {

    private fun line(text: String, left: Int = 0, top: Int = 0, right: Int = left + 40 * text.length, bottom: Int = top + 40) =
        OcrLine(text, Box(left, top, right, bottom))

    private fun prices(vararg texts: String) = PriceParser.scan(texts.mapIndexed { i, t -> line(t, top = i * 100) }).prices

    private fun single(text: String): DetectedPrice = prices(text).single()

    @Test
    fun plainYuanPrices() {
        assertEquals(535.0, single("¥535").min, 0.0)
        assertEquals(4698.9, single("¥4698.9").min, 1e-9)
        assertEquals(20.56, single("¥20.56").min, 1e-9)
        assertEquals(19.9, single("￥19.9").min, 1e-9)
    }

    @Test
    fun priceWithSmallDecimalsReadWithSpaces() {
        assertEquals(39.9, single("¥ 39 .9").min, 1e-9)
    }

    @Test
    fun fullWidthDigitsAndThousandsSeparators() {
        assertEquals(1299.0, single("￥１,２９９").min, 0.0)
        assertEquals(1299.0, single("¥1,299.00").min, 0.0)
    }

    @Test
    fun yuanWrittenAfterTheAmount() {
        val p = single("官方立减141元")
        assertEquals(141.0, p.min, 0.0)
        assertEquals(PriceKind.SAVING, p.kind)
    }

    @Test
    fun savingInsideAPercentDeal() {
        val p = single("官方立减15%省59元")
        assertEquals(59.0, p.min, 0.0)
        assertEquals(PriceKind.SAVING, p.kind)
    }

    @Test
    fun dealBannerWithAfterAndBeforeDiscount() {
        val ps = prices("店铺优惠后¥329起 | 优惠前¥388起")
        assertEquals(2, ps.size)
        assertEquals(329.0, ps[0].min, 0.0)
        assertEquals(PriceKind.CURRENT, ps[0].kind)
        assertTrue(ps[0].from)
        assertEquals(388.0, ps[1].min, 0.0)
        assertEquals(PriceKind.ORIGINAL, ps[1].kind)
        assertTrue(ps[1].from)
    }

    @Test
    fun skuSheetHeader() {
        val ps = prices("店铺优惠后¥796 | 优惠前¥937")
        assertEquals(listOf(796.0, 937.0), ps.map { it.min })
        assertEquals(listOf(PriceKind.CURRENT, PriceKind.ORIGINAL), ps.map { it.kind })
    }

    @Test
    fun skuVariantWithPriceAtTheEnd() {
        val p = single("SC70第三空间【360黑色/无风扇】6.67英寸裸眼3D曲面屏 ¥726")
        assertEquals(726.0, p.min, 0.0)
        assertEquals(PriceKind.CURRENT, p.kind)
    }

    @Test
    fun ranges() {
        val p = single("¥29-59")
        assertEquals(29.0, p.min, 0.0)
        assertEquals(59.0, p.max!!, 0.0)
        assertEquals(59.0, single("¥29～¥59").max!!, 0.0)
        assertEquals(59.0, single("29-59元").max!!, 0.0)
    }

    @Test
    fun rangeWhoseEndIsLowerIsNotARange() {
        assertNull(single("¥329-5").max)
    }

    @Test
    fun tenThousands() {
        assertEquals(12000.0, single("¥1.2万").min, 0.0)
    }

    @Test
    fun priceWords() {
        assertEquals(PriceKind.CURRENT, single("券后19.9").kind)
        assertEquals(PriceKind.ORIGINAL, single("原价 388").kind)
        assertEquals(PriceKind.CURRENT, single("¥329优惠后").kind)
    }

    @Test
    fun closestPriceWordWins() {
        val ps = prices("满300减30 到手¥199")
        assertEquals(199.0, ps.single().min, 0.0)
        assertEquals(PriceKind.CURRENT, ps.single().kind)
    }

    @Test
    fun numbersThatArentPrices() {
        val none = listOf(
            "官方立减88折起", "100+人付款", "全网热销2000+", "6.67英寸2K曲面屏", "360风扇",
            "12月14日 24点结束", "18:28:09", "店铺超42%的人复购", "超1千人加购", "1/7 宝贝展示",
            "SC70第三空间【", "颜色分类（10）", "6年", "RTX2060 2070 2080SUPER", "1.2万人付款",
            "Y2K", "Y7",
        )
        none.forEach { assertTrue("\"$it\" isn't a price", prices(it).isEmpty()) }
    }

    @Test
    fun ocrReadingTheYuanSignAsY() {
        assertEquals(329.0, single("Y329").min, 0.0)
        assertEquals(19.9, single("Y19.9").min, 1e-9)
    }

    @Test
    fun taobaosOwnConversionIsForeignNotAPrice() {
        val scan = PriceParser.scan(listOf(line("約\$49.71"), line("券后约 $ 49.71-120.28", top = 100)))
        assertTrue(scan.prices.isEmpty())
        assertEquals(listOf("USD", "USD"), scan.foreign.map { it.currency })
    }

    @Test
    fun yuanPriceNextToForeignAmount() {
        val scan = PriceParser.scan(listOf(line("¥329 约\$49.71")))
        assertEquals(329.0, scan.prices.single().min, 0.0)
        assertEquals("USD", scan.foreign.single().currency)
    }

    @Test
    fun smallYuanSignReadAsItsOwnLineIsJoined() {
        // Taobao: a small "¥" left of big digits, read as two lines on one row.
        val yuan = OcrLine("¥", Box(20, 1340, 40, 1365))
        val digits = OcrLine("329", Box(42, 1320, 125, 1368))
        val p = PriceParser.scan(listOf(digits, yuan)).prices.single()
        assertEquals(329.0, p.min, 0.0)
        assertEquals(20, p.box.left)
    }

    @Test
    fun decimalsReadAsTheirOwnLineAreJoined() {
        val main = OcrLine("¥39", Box(0, 0, 90, 50))
        val cents = OcrLine(".90", Box(92, 20, 130, 48))
        assertEquals(39.9, PriceParser.scan(listOf(main, cents)).prices.single().min, 1e-9)
    }

    @Test
    fun linesOnDifferentRowsAreNotJoined() {
        val yuan = OcrLine("¥", Box(20, 0, 40, 25))
        val digits = OcrLine("329", Box(42, 200, 125, 248))
        assertTrue(PriceParser.scan(listOf(yuan, digits)).prices.isEmpty())
    }

    @Test
    fun boxIsEstimatedWithinTheLine() {
        // 6 CJK characters, then "¥726" (4 narrow characters): the price is at the right end.
        val l = OcrLine("曲面屏三风扇¥726", Box(0, 0, 820, 40))
        val p = PriceParser.scan(listOf(l)).prices.single()
        assertTrue("price starts right of the text: ${p.box}", p.box.left > 500)
        assertEquals(820, p.box.right)
        assertEquals(40, p.lineHeight)
    }

    @Test
    fun parseAmountRejectsNonsense() {
        assertNull(PriceParser.parseAmount("0"))
        assertNull(PriceParser.parseAmount("abc"))
        assertFalse(PriceParser.parseAmount("1,299.00") == null)
    }

    @Test
    fun priceOnlyTexts() {
        listOf("¥726", "¥329起", "￥4698.9", "約\$49.71", "¥29-59", "¥99 | ¥129", "(¥19.9)").forEach {
            assertTrue("\"$it\" is only a price", PriceParser.isPriceOnly(it))
        }
        listOf("原价 388", "¥329优惠后", "官方立减141元", "商品", "100+人付款", "", "Hello ¥5").forEach {
            assertFalse("\"$it\" has something to translate", PriceParser.isPriceOnly(it))
        }
    }
}
