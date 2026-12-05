package app.tapslate.ocr

import app.tapslate.translate.TextSegment

/**
 * Reads the text on a screenshot. Generic over the image type so the translate flow can be
 * tested on the plain JVM; on the phone [I] is `android.graphics.Bitmap` ([MlKitTextRecognizer]).
 */
interface TextRecognizer<in I> {
    suspend fun recognize(image: I, script: ScreenScript): List<TextSegment>

    /** Frees the loaded OCR model. */
    fun close()
}
