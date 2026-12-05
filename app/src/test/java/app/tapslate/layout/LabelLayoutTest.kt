package app.tapslate.layout

import app.tapslate.translate.TextSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

class LabelLayoutTest {

    /** Monospace text: each character is half the text size wide, each line 1.1× the text size tall. */
    private object Mono : TextMeasurer {
        override fun width(text: String, textPx: Float) = text.length * textPx / 2

        override fun height(text: String, textPx: Float, width: Int): Int {
            val perLine = maxOf(1, (width / (textPx / 2)).toInt())
            val lines = ceil(text.length / perLine.toDouble()).toInt().coerceAtLeast(1)
            return ceil(lines * textPx * 1.1).toInt()
        }
    }

    private val screen = Box(0, 0, 1000, 2000)
    private val layout = LabelLayout(screen, Mono, minTextPx = 24f, maxTextPx = 60f, pad = 4, stepPx = 2f)

    private fun segment(id: Int, box: Box, lineHeight: Int = box.height) = TextSegment(id, "src", box, lineHeight)

    private fun assertNoOverlap(labels: List<Label>) {
        for (a in labels) for (b in labels) if (a !== b) assertFalse("$a overlaps $b", a.box.intersects(b.box))
    }

    @Test
    fun textSizeFollowsSourceLineHeightWithinLimits() {
        assertEquals(34f, layout.targetTextPx(40), 0.01f)
        assertEquals(24f, layout.targetTextPx(10), 0.01f)
        assertEquals(60f, layout.targetTextPx(200), 0.01f)
    }

    @Test
    fun shortTranslationStaysOnItsSourceBox() {
        val box = Box(100, 100, 500, 140)
        val label = layout.place(listOf(segment(0, box)), mapOf(0 to "Hello")).single()
        assertEquals(box.inflate(4), label.box)
        assertEquals(34f, label.textPx, 0.01f)
    }

    @Test
    fun longSingleLineGrowsSidewaysIntoFreeSpace() {
        val box = Box(100, 100, 300, 140) // room for ~11 characters at 34px
        val text = "Einstellungen speichern" // 23 characters
        val label = layout.place(listOf(segment(0, box)), mapOf(0 to text)).single()

        assertEquals(34f, label.textPx, 0.01f)
        assertTrue("should widen: ${label.box}", label.box.width > box.width + 100)
        assertEquals(box.top - 4, label.box.top)
        assertEquals(box.bottom + 4, label.box.bottom)
    }

    @Test
    fun paragraphGrowsDownIntoFreeSpaceKeepingItsWidth() {
        val box = Box(100, 100, 500, 220) // three lines of 40px
        val text = "x".repeat(23 * 6) // six lines at 34px in this width
        val label = layout.place(listOf(segment(0, box, lineHeight = 40)), mapOf(0 to text)).single()

        assertEquals(34f, label.textPx, 0.01f)
        assertEquals(box.left - 4, label.box.left)
        assertEquals(box.right + 4, label.box.right)
        assertEquals(box.top - 4, label.box.top)
        assertTrue(label.box.height > box.height)
    }

    @Test
    fun growthStopsAtNeighbourAndTextShrinksInstead() {
        val first = segment(0, Box(100, 100, 300, 140))
        val right = segment(1, Box(320, 100, 600, 140))
        val below = segment(2, Box(100, 150, 600, 190))
        val above = segment(3, Box(100, 40, 600, 80))
        val left = segment(4, Box(0, 100, 90, 140))
        val labels = layout.place(
            listOf(first, right, below, above, left),
            mapOf(0 to "Einstellungen", 1 to "OK", 2 to "Fine", 3 to "Top", 4 to "L"),
        )

        assertNoOverlap(labels)
        val label = labels.first { it.id == 0 }
        // Widening to the neighbour leaves room for one line at 32px, but not at 34px.
        assertEquals(32f, label.textPx, 0.01f)
    }

    @Test
    fun neverShrinksBelowMinimumEvenWithoutRoom() {
        val first = segment(0, Box(100, 100, 200, 130))
        val wall = listOf(
            segment(1, Box(0, 60, 1000, 90)), // above
            segment(2, Box(0, 140, 1000, 170)), // below
            segment(3, Box(0, 100, 90, 130)), // left
            segment(4, Box(210, 100, 1000, 130)), // right
        )
        val text = "A much longer translation that cannot possibly fit"
        val label = layout.place(listOf(first) + wall, (0..4).associateWith { if (it == 0) text else "." })
            .first { it.id == 0 }

        assertEquals(24f, label.textPx, 0.01f)
        val needed = Mono.height(text, 24f, label.box.width - 8) + 8
        assertEquals(needed, label.box.height)
    }

    @Test
    fun labelsDoNotOverlapWhenAllGrow() {
        val segments = (0 until 5).map { segment(it, Box(50, 100 + it * 120, 400, 140 + it * 120)) }
        val translations = segments.associate { it.id to "Eine deutlich längere Übersetzung Nummer ${it.id}" }
        val labels = layout.place(segments, translations)

        assertEquals(5, labels.size)
        assertNoOverlap(labels)
        labels.forEach { assertTrue(it.textPx >= 24f) }
    }

    @Test
    fun staysOnScreen() {
        val box = Box(850, 1950, 990, 1990) // bottom-right corner
        val label = layout.place(listOf(segment(0, box)), mapOf(0 to "Eine sehr lange Übersetzung hier")).single()
        assertTrue(label.box.left >= 0 && label.box.top >= 0)
        assertTrue(label.box.right <= 1000 && label.box.bottom <= 2000)
    }

    @Test
    fun segmentsWithoutTranslationAreSkipped() {
        val labels = layout.place(
            listOf(segment(0, Box(0, 0, 100, 40)), segment(1, Box(0, 100, 100, 140))),
            mapOf(1 to "Hi", 0 to " "),
        )
        assertEquals(listOf(1), labels.map { it.id })
    }
}
