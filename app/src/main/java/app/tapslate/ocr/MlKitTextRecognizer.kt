package app.tapslate.ocr

import android.graphics.Bitmap
import app.tapslate.core.await
import app.tapslate.layout.Box
import app.tapslate.layout.OcrLine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer as MlKitRecognizer

/**
 * On-device OCR with ML Kit's bundled models. The screenshot never leaves the phone;
 * only the recognised text is sent to the translation provider.
 *
 * The Latin model can't read CJK or Devanagari (it turns them into junk letters), so the
 * model follows [ScreenScript]. The non-Latin models also read Latin text.
 */
class MlKitTextRecognizer : TextRecognizer<Bitmap> {
    private var current: Pair<ScreenScript, MlKitRecognizer>? = null

    /** Keeps only one recognizer loaded; switching script frees the previous model. */
    @Synchronized
    private fun recognizer(script: ScreenScript): MlKitRecognizer {
        current?.let { (s, r) -> if (s == script) return r else r.close() }
        return TextRecognition.getClient(script.options()).also { current = script to it }
    }

    override suspend fun recognize(image: Bitmap, script: ScreenScript): List<OcrLine> {
        val result = recognizer(script).process(InputImage.fromBitmap(image, 0)).await()
        return result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            OcrLine(line.text, Box(box.left, box.top, box.right, box.bottom)).takeIf { line.text.isNotBlank() }
        }
    }

    @Synchronized
    override fun close() {
        current?.second?.close()
        current = null
    }
}
