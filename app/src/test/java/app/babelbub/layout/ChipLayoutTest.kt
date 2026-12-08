package app.babelbub.layout

import app.babelbub.price.PriceChip
import app.babelbub.price.PriceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ChipLayoutTest {

    /** Each character is half the text size wide; one line is 1.2× the text size tall. */
    private object Mono : TextMeasurer {
        override fun width(text: String, textPx: Float) = text.length * textPx / 2
        override fun height(text: String, textPx: Float, width: Int) = (textPx * 1.2f).toInt()
    }

    private val screen = Box(0, 0, 1000, 2000)
    private val layout = ChipLayout(screen, Mono, minTextPx = 20f, maxTextPx = 40f, pad = 4, gap = 2)

    private fun chip(anchor: Box, text: String = "≈ 205,600 Ar") = PriceChip(text, PriceKind.CURRENT, anchor, anchor.height)

    @Test
    fun goesRightOfAPriceThatEndsItsLine() {
        val line = Box(100, 500, 780, 540)
        val placed = layout.place(listOf(chip(Box(700, 500, 780, 540))), listOf(line))
        val box = placed.single().box
        assertEquals(782, box.left)
        assertFalse(box.intersects(Box(700, 500, 780, 540)))
    }

    @Test
    fun goesBelowWhenTheRightIsTaken() {
        val anchor = Box(20, 1320, 120, 1368)
        val nextToIt = Box(130, 1320, 400, 1368)
        val box = layout.place(listOf(chip(anchor)), listOf(nextToIt)).single().box
        assertEquals(anchor.left, box.left)
        assertEquals(anchor.bottom + 2, box.top)
    }

    @Test
    fun goesAboveWhenRightAndBelowAreTaken() {
        val anchor = Box(20, 1320, 120, 1368)
        val obstacles = listOf(Box(130, 1320, 400, 1368), Box(0, 1372, 600, 1420))
        val box = layout.place(listOf(chip(anchor)), obstacles).single().box
        assertEquals(anchor.top - 2, box.bottom)
    }

    @Test
    fun noRoomAnywhereStillShowsTheChipBelow() {
        val anchor = Box(20, 1320, 120, 1368)
        val obstacles = listOf(Box(130, 1300, 1000, 1400), Box(0, 1372, 1000, 1500), Box(0, 1000, 1000, 1318))
        val box = layout.place(listOf(chip(anchor)), obstacles).single().box
        assertEquals(anchor.bottom + 2, box.top)
    }

    @Test
    fun theLineHoldingOnlyThePriceIsNotInTheWay() {
        val anchor = Box(300, 500, 400, 540)
        val ownLine = Box(295, 498, 405, 542)
        val box = layout.place(listOf(chip(anchor)), listOf(ownLine)).single().box
        assertEquals(402, box.left)
    }

    @Test
    fun chipThatWouldLeaveTheScreenOnTheRightGoesBelow() {
        val anchor = Box(800, 500, 900, 540)
        val box = layout.place(listOf(chip(anchor)), emptyList()).single().box
        assertEquals(anchor.bottom + 2, box.top)
    }

    @Test
    fun chipsDontOverlapEachOther() {
        val a = Box(20, 500, 120, 540)
        val b = Box(20, 600, 120, 640)
        val placed = layout.place(listOf(chip(a, "≈ 205,600,000 Ar"), chip(b, "≈ 205,600,000 Ar")), emptyList())
        assertFalse(placed[0].box.intersects(placed[1].box))
    }
}
