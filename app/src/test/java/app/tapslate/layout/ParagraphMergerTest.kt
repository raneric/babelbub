package app.tapslate.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class ParagraphMergerTest {

    /** A line [h] px tall whose top is at [top]. */
    private fun line(text: String, left: Int, top: Int, right: Int, h: Int = 20) =
        OcrLine(text, Box(left, top, right, top + h))

    @Test
    fun linesOfOneParagraphAreMerged() {
        val lines = listOf(
            line("The quick brown fox", 10, 100, 300),
            line("jumps over the lazy", 10, 128, 290),
            line("dog.", 10, 156, 60),
        )

        val result = ParagraphMerger.merge(lines, joinsWithoutSpace = false)

        assertEquals(1, result.size)
        assertEquals("The quick brown fox jumps over the lazy dog.", result[0].text)
        assertEquals(Box(10, 100, 300, 176), result[0].bounds)
        assertEquals(20, result[0].lineHeight)
    }

    @Test
    fun bigGapStartsNewParagraph() {
        val lines = listOf(
            line("First paragraph", 10, 100, 300),
            line("Second paragraph", 10, 160, 300),
        )
        assertEquals(
            listOf("First paragraph", "Second paragraph"),
            ParagraphMerger.merge(lines, false).map { it.text },
        )
    }

    @Test
    fun differentTextSizeStartsNewParagraph() {
        val lines = listOf(
            line("Big title", 10, 100, 300, h = 40),
            line("Body text right below", 10, 145, 300, h = 20),
        )
        assertEquals(2, ParagraphMerger.merge(lines, false).size)
    }

    @Test
    fun sideBySideColumnsStaySeparate() {
        val lines = listOf(
            line("Left column one", 10, 100, 200),
            line("Right column one", 300, 100, 500),
            line("Left column two", 10, 128, 200),
            line("Right column two", 300, 128, 500),
        )

        val result = ParagraphMerger.merge(lines, false)

        assertEquals(listOf("Left column one Left column two", "Right column one Right column two"), result.map { it.text })
        assertEquals(listOf(0, 1), result.map { it.id })
    }

    @Test
    fun centredLinesMerge() {
        val lines = listOf(
            line("A centred heading that wraps", 50, 100, 450),
            line("onto two lines", 160, 128, 340),
        )
        assertEquals(1, ParagraphMerger.merge(lines, false).size)
    }

    @Test
    fun shiftedLineWithLittleOverlapStaysSeparate() {
        val lines = listOf(
            line("Label", 10, 100, 110),
            line("Value far to the right", 90, 126, 400),
        )
        assertEquals(2, ParagraphMerger.merge(lines, false).size)
    }

    @Test
    fun inputOrderDoesNotMatter() {
        val lines = listOf(
            line("dog.", 10, 156, 60),
            line("The quick brown fox", 10, 100, 300),
            line("jumps over the lazy", 10, 128, 290),
        )
        assertEquals("The quick brown fox jumps over the lazy dog.", ParagraphMerger.merge(lines, false).single().text)
    }

    @Test
    fun paragraphsComeInReadingOrderWithFreshIds() {
        val lines = listOf(
            line("Bottom", 10, 400, 200),
            line("Top", 10, 100, 200),
        )
        val result = ParagraphMerger.merge(lines, false)
        assertEquals(listOf("Top", "Bottom"), result.map { it.text })
        assertEquals(listOf(0, 1), result.map { it.id })
    }

    @Test
    fun blankLinesAreDropped() {
        val lines = listOf(line("  ", 10, 100, 200), line("Text", 10, 300, 200))
        assertEquals(listOf("Text"), ParagraphMerger.merge(lines, false).map { it.text })
    }

    @Test
    fun cjkLinesJoinWithoutSpace() {
        val lines = listOf(line("今日はいい", 10, 100, 300), line("天気ですね。", 10, 128, 300))
        assertEquals("今日はいい天気ですね。", ParagraphMerger.merge(lines, joinsWithoutSpace = true).single().text)
    }

    @Test
    fun hyphenatedWordIsRejoined() {
        assertEquals("a translation here", ParagraphMerger.join(listOf("a transla-", "tion here"), false))
    }

    @Test
    fun hyphenBeforeCapitalOrNumberIsKept() {
        assertEquals("Jean- Paul", ParagraphMerger.join(listOf("Jean-", "Paul"), false))
        assertEquals("pages 10- 12", ParagraphMerger.join(listOf("pages 10-", "12"), false))
    }

    @Test
    fun emptyInput() {
        assertEquals(emptyList<Any>(), ParagraphMerger.merge(emptyList(), false))
    }
}
