package app.tapslate.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import app.tapslate.translate.TextSegment

/**
 * Full-screen, see-through layer that draws each translation on top of the
 * text it replaces. Tap anywhere or press Back to close it.
 *
 * Its window must be focusable (see [fullScreenOverlayParams]) to receive Back.
 */
class ResultOverlay(
    context: Context,
    segments: List<TextSegment>,
    translations: Map<Int, String>,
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
        val pad = dp(2f).toInt()

        segments.forEach { segment ->
            val translated = translations[segment.id] ?: return@forEach
            val box = segment.bounds
            val label = TextView(context).apply {
                text = translated
                setTextColor(Color.BLACK)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(pad, 0, pad, 0)
                background = GradientDrawable().apply {
                    setColor(Color.argb(240, 255, 255, 255))
                    cornerRadius = radius
                }
                TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    this, 6, 22, 1, TypedValue.COMPLEX_UNIT_SP,
                )
                setOnLongClickListener {
                    copyToClipboard(context, translated)
                    true
                }
            }
            val params = LayoutParams(box.width() + pad * 2, box.height() + pad * 2).apply {
                leftMargin = box.left - pad
                topMargin = box.top - pad
            }
            addView(label, params)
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

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Tapslate", text))
    }
}
