package app.babelbub.layout

import app.babelbub.price.PriceChip

/** Where to draw one converted price. [index] is its position in the list given to [ChipLayout.place]. */
data class PlacedChip(val index: Int, val text: String, val box: Box, val textPx: Float)

/**
 * Places converted-price chips next to the prices they convert, without covering them:
 * to the right of the price if that space is free (prices often end their line), else
 * just below, else just above. When every side is taken the chip goes below anyway: a
 * chip over other text beats no chip.
 *
 * @param gap space between a price and its chip
 */
class ChipLayout(
    private val screen: Box,
    private val measurer: TextMeasurer,
    private val minTextPx: Float,
    private val maxTextPx: Float,
    private val pad: Int,
    private val gap: Int,
) {
    init {
        require(minTextPx in 1f..maxTextPx) { "minTextPx must be between 1 and maxTextPx" }
    }

    /**
     * @param obstacles what chips should keep clear of: other text and drawn translations.
     *   Chips also keep clear of every price and of each other.
     */
    fun place(chips: List<PriceChip>, obstacles: List<Box>): List<PlacedChip> {
        val placed = mutableListOf<PlacedChip>()
        val anchors = chips.map { it.anchor }
        chips.forEachIndexed { index, chip ->
            val size = (chip.lineHeight * TEXT_PER_LINE_HEIGHT).coerceIn(minTextPx, maxTextPx)
            val width = measurer.width(chip.text, size).toInt() + 1 + pad * 2
            val height = measurer.height(chip.text, size, width - pad * 2) + pad * 2
            val a = chip.anchor
            val midY = a.centerY - height / 2
            val candidates = listOf(
                Box(a.right + gap, midY, a.right + gap + width, midY + height),
                Box(a.left, a.bottom + gap, a.left + width, a.bottom + gap + height),
                Box(a.left, a.top - gap - height, a.left + width, a.top - gap),
            )
            // The price's own OCR box (or translation) isn't in the way when it's mostly the price itself.
            val taken = obstacles.filterNot { it.contains(a) && a.width * 10 >= it.width * 6 } +
                anchors + placed.map { it.box }
            val box = candidates.firstOrNull { c -> c.isInside(screen) && taken.none { it.intersects(c) } }
                ?: candidates[1].fitInside(screen)
            placed += PlacedChip(index, chip.text, box, size)
        }
        return placed
    }

    private fun Box.contains(other: Box) =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    private fun Box.isInside(area: Box) = area.contains(this)

    companion object {
        /** Chips are a bit smaller than the price they follow, so they read as secondary. */
        internal const val TEXT_PER_LINE_HEIGHT = 0.6f
    }
}
