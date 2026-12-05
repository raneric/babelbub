package app.babelbub.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.content.ContextCompat
import app.babelbub.R
import kotlin.math.abs

/**
 * The floating bubble: adds it over other apps, lets the user drag it, and calls [onTap]
 * on a tap (not after a drag). Also shows the bubble's states during a translation.
 */
class BubbleController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onTap: () -> Unit,
) {
    private var view: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var screenWidth = 0
    private var screenHeight = 0

    /** Adds the bubble at the right edge, a third of the way down the screen. */
    @SuppressLint("ClickableViewAccessibility")
    fun show(screenWidth: Int, screenHeight: Int) {
        if (view != null) return
        this.screenWidth = screenWidth
        this.screenHeight = screenHeight
        val density = context.resources.displayMetrics.density
        val size = (56 * density).toInt()
        val pad = (14 * density).toInt()

        val bubble = ImageView(context).apply {
            setImageResource(R.drawable.ic_bubble)
            setColorFilter(Color.WHITE)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(context, R.color.babelbub_primary))
            }
            elevation = 8f
            contentDescription = context.getString(R.string.bubble_description)
        }

        val layout = overlayParams(size, size).apply {
            x = screenWidth - size - pad
            y = screenHeight / 3
        }

        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        bubble.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = layout.x; startY = layout.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        layout.x = startX + dx.toInt()
                        layout.y = startY + dy.toInt()
                        windowManager.updateViewLayout(v, layout)
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragging) onTap()
            }
            true
        }

        windowManager.addView(bubble, layout)
        view = bubble
        params = layout
    }

    /**
     * Keeps the bubble on screen after a rotation: it stays on the same side (left or right)
     * and at the same relative height.
     */
    fun onScreenResized(newWidth: Int, newHeight: Int) {
        val bubble = view ?: return
        val layout = params ?: return
        if (newWidth == screenWidth && newHeight == screenHeight) return
        val size = bubble.width.takeIf { it > 0 } ?: layout.width
        val pad = (14 * context.resources.displayMetrics.density).toInt()
        val wasOnRight = screenWidth > 0 && layout.x + size / 2 > screenWidth / 2
        val relativeY = if (screenHeight > 0) layout.y.toFloat() / screenHeight else 1f / 3

        layout.x = if (wasOnRight) newWidth - size - pad else layout.x.coerceIn(0, maxOf(0, newWidth - size))
        layout.y = (relativeY * newHeight).toInt().coerceIn(0, maxOf(0, newHeight - size))
        screenWidth = newWidth
        screenHeight = newHeight
        runCatching { windowManager.updateViewLayout(bubble, layout) }
    }

    /** Hidden so it isn't in the screenshot. */
    fun hideForCapture() {
        view?.visibility = View.INVISIBLE
    }

    /** Visible but dimmed while the translation runs. */
    fun dim() {
        view?.visibility = View.VISIBLE
        view?.alpha = 0.5f
    }

    fun restore() {
        view?.visibility = View.VISIBLE
        view?.alpha = 1f
    }

    /** Re-adds the bubble so it stays above a window added after it (the translations). */
    fun bringToFront() {
        val bubble = view ?: return
        windowManager.removeView(bubble)
        windowManager.addView(bubble, params)
    }

    fun remove() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        params = null
    }
}
