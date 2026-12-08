package app.babelbub.price

import app.babelbub.layout.Box
import app.babelbub.translate.TextSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Texts from a Tmall product page translated into English (Dec 2026). */
class PriceAnnotatorTest {

    private fun chip(
        text: String,
        original: String,
        min: Double,
        max: Double? = null,
        kind: PriceKind = PriceKind.CURRENT,
        anchor: Box = Box(100, 300, 200, 340),
    ) = PriceChip(text, kind, anchor, anchor.height, original, min, max)

    private fun AnnotatedText.highlighted() = highlights.map { text.substring(it.start, it.end) }

    @Test
    fun conversionGoesRightAfterEachPrice() {
        val out = PriceAnnotator.annotate(
            "Double 12 carnival shop discount after ¥ 699 1 discount before ¥ 823 F official reduction 15% (save 124 yuan)",
            listOf(
                chip("≈ 483,500 Ar+", "¥699+", 699.0, anchor = Box(190, 310, 310, 360)),
                chip("≈ 569,300 Ar+", "¥823+", 823.0, kind = PriceKind.ORIGINAL, anchor = Box(450, 310, 560, 360)),
                chip("≈ 85,773 Ar", "¥124", 124.0, kind = PriceKind.SAVING, anchor = Box(250, 380, 330, 410)),
            ),
        )
        assertEquals(
            "Double 12 carnival shop discount after ¥ 699 ≈ 483,500 Ar+ 1 discount before ¥ 823 ≈ 569,300 Ar+ " +
                "F official reduction 15% (save 124 yuan ≈ 85,773 Ar)",
            out.text,
        )
        assertEquals(listOf("≈ 483,500 Ar+", "≈ 569,300 Ar+", "≈ 85,773 Ar"), out.highlighted())
        assertEquals(listOf(PriceKind.CURRENT, PriceKind.ORIGINAL, PriceKind.SAVING), out.highlights.map { it.kind })
    }

    @Test
    fun percentIsNotAnAmount() {
        val out = PriceAnnotator.annotate("15% off, now 15", listOf(chip("≈ 10,375 Ar", "¥15", 15.0)))
        assertEquals("15% off, now 15 ≈ 10,375 Ar", out.text)
    }

    @Test
    fun amountMissingFromTheTranslationIsAddedAtTheEndWithTheOriginal() {
        val out = PriceAnnotator.annotate(
            "Can also enjoy: Tao gold coins can offset",
            listOf(chip("≈ 11,386 Ar+", "¥16.46+", 16.46)),
        )
        assertEquals("Can also enjoy: Tao gold coins can offset ¥16.46+ ≈ 11,386 Ar+", out.text)
        assertEquals(listOf("¥16.46+ ≈ 11,386 Ar+"), out.highlighted())
    }

    @Test
    fun rangesGoAfterTheHighEnd() {
        val out = PriceAnnotator.annotate("Price ¥29-59, free shipping", listOf(chip("≈ 20,000–40,800 Ar", "¥29–59", 29.0, 59.0)))
        assertEquals("Price ¥29-59 ≈ 20,000–40,800 Ar, free shipping", out.text)
    }

    @Test
    fun thousandsSeparatorsAndDecimals() {
        val a = PriceAnnotator.annotate("Now ¥1,299.00 only", listOf(chip("≈ 898,500 Ar", "¥1,299", 1299.0)))
        assertEquals("Now ¥1,299.00 ≈ 898,500 Ar only", a.text)
    }

    @Test
    fun theSameAmountTwiceIsUsedInReadingOrder() {
        val out = PriceAnnotator.annotate(
            "¥329 black ¥329 white",
            listOf(
                chip("≈ B", "¥329", 329.0, anchor = Box(300, 0, 340, 20)),
                chip("≈ A", "¥329", 329.0, anchor = Box(0, 0, 40, 20)),
            ),
        )
        assertEquals("¥329 ≈ A black ¥329 ≈ B white", out.text)
    }

    @Test
    fun pricesGoToTheParagraphTheyWereFoundIn() {
        val banner = TextSegment(0, "店铺优惠后¥699起", Box(0, 300, 600, 360))
        val coupon = TextSegment(1, "券后约 $ 105.55-875.35", Box(0, 520, 500, 560))
        val untranslated = TextSegment(2, "¥726", Box(700, 800, 800, 840))
        val texts = PriceAnnotator.annotate(
            listOf(banner, coupon, untranslated),
            mapOf(0 to "After shop discount ¥699 and up", 1 to "After the coupon, about $105.55-875.35"),
            listOf(
                chip("≈ 483,500 Ar+", "¥699+", 699.0, anchor = Box(190, 310, 310, 360)),
                chip("≈ 502,200 Ar", "¥726", 726.0, anchor = Box(700, 800, 800, 840)),
            ),
        )
        assertEquals("After shop discount ¥699 ≈ 483,500 Ar+ and up", texts.getValue(0).text)
        assertEquals("After the coupon, about $105.55-875.35", texts.getValue(1).text)
        assertTrue(texts.getValue(1).highlights.isEmpty())
        assertEquals("¥726 ≈ 502,200 Ar", texts.getValue(2).text)
    }

    @Test
    fun segmentsWithoutTranslationOrPriceAreLeftOut() {
        val texts = PriceAnnotator.annotate(listOf(TextSegment(0, "x", Box(0, 0, 10, 10))), emptyMap(), emptyList())
        assertTrue(texts.isEmpty())
    }
}
