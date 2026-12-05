package app.tapslate.ocr

import android.graphics.Bitmap
import app.tapslate.core.await
import app.tapslate.translate.TextSegment
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer

/**
 * On-device OCR with ML Kit's bundled models. The screenshot never leaves the phone;
 * only the recognised text is sent to the translation provider.
 *
 * The Latin model can't read CJK or Devanagari (it turns them into junk letters), so the
 * model follows [ScreenScript]. The non-Latin models also read Latin text.
 */
object TextExtractor {
    private var current: Pair<ScreenScript, TextRecognizer>? = null

    /** Keeps only one recognizer loaded; switching script frees the previous model. */
    @Synchronized
    private fun recognizer(script: ScreenScript): TextRecognizer {
        current?.let { (s, r) -> if (s == script) return r else r.close() }
        return TextRecognition.getClient(script.options()).also { current = script to it }
    }

    suspend fun extract(bitmap: Bitmap, script: ScreenScript): List<TextSegment> {
        val result = recognizer(script).process(InputImage.fromBitmap(bitmap, 0)).await()
        return result.textBlocks
            .filter { it.boundingBox != null && it.text.isNotBlank() }
            .mapIndexed { index, block ->
                TextSegment(
                    id = index,
                    // CJK lines are joined without a space; Latin words need one.
                    text = block.text.replace("\n", if (script.joinsWithoutSpace) "" else " "),
                    bounds = block.boundingBox!!,
                )
            }
    }

    @Synchronized
    fun close() {
        current?.second?.close()
        current = null
    }
}
