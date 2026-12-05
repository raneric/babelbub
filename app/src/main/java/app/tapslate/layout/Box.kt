package app.tapslate.layout

/**
 * A rectangle in screen pixels. Plain Kotlin instead of `android.graphics.Rect` so the
 * merging and layout code runs, and is tested, on the plain JVM.
 */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2

    fun union(other: Box) = Box(
        minOf(left, other.left), minOf(top, other.top),
        maxOf(right, other.right), maxOf(bottom, other.bottom),
    )

    val centerY get() = (top + bottom) / 2

    /** The part of this box inside [area]. */
    fun clampTo(area: Box) = Box(
        left.coerceIn(area.left, area.right), top.coerceIn(area.top, area.bottom),
        right.coerceIn(area.left, area.right), bottom.coerceIn(area.top, area.bottom),
    )

    fun inflate(by: Int) = Box(left - by, top - by, right + by, bottom + by)

    /** True when the two boxes share some area (touching edges don't count). */
    fun intersects(other: Box) =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    fun overlapsHorizontally(other: Box) = left < other.right && other.left < right
    fun overlapsVertically(other: Box) = top < other.bottom && other.top < bottom

    /** Moves the box inside [area] where possible, shrinking it only when it is bigger than [area]. */
    fun fitInside(area: Box): Box {
        val w = minOf(width, area.width)
        val h = minOf(height, area.height)
        val l = left.coerceIn(area.left, area.right - w)
        val t = top.coerceIn(area.top, area.bottom - h)
        return Box(l, t, l + w, t + h)
    }
}
