package app.tapslate.ocr

import android.graphics.Bitmap
import app.tapslate.settings.ScreenScript
import app.tapslate.translate.TextSegment
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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
        val options = when (script) {
            ScreenScript.LATIN -> TextRecognizerOptions.DEFAULT_OPTIONS
            ScreenScript.CHINESE -> ChineseTextRecognizerOptions.Builder().build()
            ScreenScript.JAPANESE -> JapaneseTextRecognizerOptions.Builder().build()
            ScreenScript.KOREAN -> KoreanTextRecognizerOptions.Builder().build()
            ScreenScript.DEVANAGARI -> DevanagariTextRecognizerOptions.Builder().build()
        }
        return TextRecognition.getClient(options).also { current = script to it }
    }

    suspend fun extract(bitmap: Bitmap, script: ScreenScript): List<TextSegment> {
        val result = suspendCancellableCoroutine { cont ->
            recognizer(script).process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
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

    private val ScreenScript.joinsWithoutSpace: Boolean
        get() = this == ScreenScript.CHINESE || this == ScreenScript.JAPANESE
}
