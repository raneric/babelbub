package app.babelbub.ocr

import app.babelbub.layout.OcrLine

/**
 * Reads the text on a screenshot, line by line. Generic over the image type so the translate
 * flow can be tested on the plain JVM; on the phone [I] is `android.graphics.Bitmap`
 * ([MlKitTextRecognizer]). Lines are grouped into paragraphs afterwards
 * ([app.babelbub.layout.ParagraphMerger]).
 */
interface TextRecognizer<in I> {
    suspend fun recognize(image: I, script: ScreenScript): List<OcrLine>

    /** Frees the loaded OCR model. */
    fun close()
}
