package app.tapslate.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import app.tapslate.translate.TextSegment

/**
 * Full-screen, see-through layer that draws each translation on top of the
 * text it replaces. Tap anywhere to close it.
 */
class ResultOverlay(
    context: Context,
    segments: List<TextSegment>,
    translations: Map<Int, String>,
    onDismiss: () -> Unit,
) : FrameLayout(context) {

    init {
        setBackgroundColor(Color.argb(40, 0, 0, 0))
        setOnClickListener { onDismiss() }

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

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Tapslate", text))
    }
}
