package app.tapslate.fakes

import app.tapslate.layout.Box
import app.tapslate.layout.OcrLine
import app.tapslate.ocr.ScreenScript
import app.tapslate.ocr.TextRecognizer

/**
 * "Reads" a String screenshot: one OCR line per text line, each 20 px tall and [lineSpacing]
 * px below the previous one. The default spacing keeps every line its own paragraph.
 * Set [error] to make it fail.
 */
class FakeTextRecognizer : TextRecognizer<String> {
    var error: Exception? = null
    var lineSpacing = 100
    val scripts = mutableListOf<ScreenScript>()

    override suspend fun recognize(image: String, script: ScreenScript): List<OcrLine> {
        scripts += script
        error?.let { throw it }
        return image.lines().filter { it.isNotBlank() }
            .mapIndexed { i, text -> OcrLine(text, Box(0, i * lineSpacing, 200, i * lineSpacing + 20)) }
    }

    override fun close() = Unit
}
