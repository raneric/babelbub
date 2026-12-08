package app.babelbub.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import app.babelbub.layout.Box
import app.babelbub.layout.ChipLayout
import app.babelbub.layout.LabelLayout
import app.babelbub.layout.TextMeasurer
import app.babelbub.price.PriceChip
import app.babelbub.price.PriceKind
import app.babelbub.translate.TextSegment

/**
 * Full-screen, see-through layer that draws each translation on top of the
 * text it replaces. Tap anywhere or press Back to close it.
 *
 * Where each label goes and how big its text is comes from [LabelLayout]: a label may grow
 * into free space around its source text and never shrinks below [MIN_TEXT_SP].
 * Converted prices are drawn as small green chips next to the original prices ([ChipLayout]).
 *
 * Its window must be focusable (see [fullScreenOverlayParams]) to receive Back.
 */
class ResultOverlay(
    context: Context,
    segments: List<TextSegment>,
    translations: Map<Int, String>,
    screenSize: Pair<Int, Int>,
    prices: List<PriceChip>,
    private val onDismiss: () -> Unit,
) : FrameLayout(context) {

    /** Android 13+: with targetSdk 36, Back arrives here instead of as KEYCODE_BACK on Android 16+. */
    private val backCallback: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) OnBackInvokedCallback { onDismiss() } else null

    init {
        setBackgroundColor(Color.argb(40, 0, 0, 0))
        setOnClickListener { onDismiss() }
        isFocusableInTouchMode = true

        val radius = dp(6f)
        val pad = dp(3f).toInt()
        val minTextPx = sp(MIN_TEXT_SP)

        val layout = LabelLayout(
            screen = Box(0, 0, screenSize.first, screenSize.second),
            measurer = StaticLayoutMeasurer(),
            minTextPx = minTextPx,
            maxTextPx = sp(MAX_TEXT_SP),
            pad = pad,
            stepPx = sp(1f),
        )
        val labels = layout.place(segments, translations)
        labels.forEach { placed ->
            val label = TextView(context).apply {
                text = placed.text
                setTextColor(Color.BLACK)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(pad, pad, pad, pad)
                background = GradientDrawable().apply {
                    setColor(Color.argb(240, 255, 255, 255))
                    cornerRadius = radius
                }
                applyTextSize(this, placed.textPx, minTextPx)
                setOnLongClickListener {
                    copyToClipboard(context, placed.text)
                    true
                }
            }
            val params = LayoutParams(placed.box.width, placed.box.height).apply {
                leftMargin = placed.box.left
                topMargin = placed.box.top
            }
            addView(label, params)
        }

        // Added last, so they're drawn over translations if they have to overlap.
        val chips = ChipLayout(
            screen = Box(0, 0, screenSize.first, screenSize.second),
            measurer = StaticLayoutMeasurer(),
            minTextPx = minTextPx,
            maxTextPx = sp(MAX_CHIP_SP),
            pad = pad,
            gap = dp(2f).toInt(),
        )
        val obstacles = segments.map { it.bounds } + labels.map { it.box }
        chips.place(prices, obstacles).forEach { placed ->
            val original = prices[placed.index].kind == PriceKind.ORIGINAL
            val chip = TextView(context).apply {
                text = placed.text
                setTextColor(Color.WHITE)
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(pad, pad, pad, pad)
                background = GradientDrawable().apply {
                    setColor(if (original) CHIP_ORIGINAL else CHIP_CURRENT)
                    cornerRadius = radius
                }
                setTextSize(TypedValue.COMPLEX_UNIT_PX, placed.textPx)
                setOnLongClickListener {
                    copyToClipboard(context, placed.text)
                    true
                }
            }
            val params = LayoutParams(placed.box.width, placed.box.height).apply {
                leftMargin = placed.box.left
                topMargin = placed.box.top
            }
            addView(chip, params)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerBack()
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) unregisterBack()
        super.onDetachedFromWindow()
    }

    /** Older Android versions, and Android 13–15 without predictive back, send Back as a key event. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onDismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun registerBack() {
        findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            backCallback as OnBackInvokedCallback,
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun unregisterBack() {
        findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(backCallback as OnBackInvokedCallback)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    /**
     * Draws at [textPx], the size the layout picked to fit. As a safety net, if the real text
     * measures a little bigger, auto-size may shrink it, but never below [minTextPx]. Auto-size
     * needs a max strictly above its min, so a label already at the minimum gets a fixed size.
     */
    private fun applyTextSize(label: TextView, textPx: Float, minTextPx: Float) {
        val min = minTextPx.toInt()
        val max = textPx.toInt()
        if (max > min) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                label, min, max, 1, TypedValue.COMPLEX_UNIT_PX,
            )
        } else {
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx)
        }
    }

    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Babelbub", text))
    }

    /** Measures text the way the label's TextView will draw it (font padding included). */
    private class StaticLayoutMeasurer : TextMeasurer {
        private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG)

        override fun width(text: String, textPx: Float): Float {
            paint.textSize = textPx
            return paint.measureText(text)
        }

        override fun height(text: String, textPx: Float, width: Int): Int {
            paint.textSize = textPx
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setIncludePad(true)
                .build()
                .height
        }
    }

    private companion object {
        /** Smallest text a translation is drawn at. Below this it's hard to read on a phone. */
        const val MIN_TEXT_SP = 12f
        const val MAX_TEXT_SP = 22f
        const val MAX_CHIP_SP = 16f

        /** Converted prices: green for what you pay, grey for the price before discount. */
        val CHIP_CURRENT = Color.argb(235, 27, 122, 58)
        val CHIP_ORIGINAL = Color.argb(220, 97, 97, 97)
    }
}
