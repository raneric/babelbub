package app.tapslate.ocr

import android.graphics.Bitmap
import app.tapslate.translate.TextSegment
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device OCR with ML Kit's bundled model. The screenshot never leaves the phone;
 * only the recognised text is sent to the translation provider.
 */
object TextExtractor {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun extract(bitmap: Bitmap): List<TextSegment> {
        val result = suspendCancellableCoroutine { cont ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
        return result.textBlocks
            .filter { it.boundingBox != null && it.text.isNotBlank() }
            .mapIndexed { index, block ->
                TextSegment(
                    id = index,
                    text = block.text.replace('\n', ' '),
                    bounds = block.boundingBox!!,
                )
            }
    }
}
