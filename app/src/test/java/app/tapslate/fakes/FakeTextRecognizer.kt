package app.tapslate.fakes

import android.graphics.Rect
import app.tapslate.ocr.ScreenScript
import app.tapslate.ocr.TextRecognizer
import app.tapslate.translate.TextSegment

/** "Reads" a String screenshot: one segment per line. Set [error] to make it fail. */
class FakeTextRecognizer : TextRecognizer<String> {
    var error: Exception? = null
    val scripts = mutableListOf<ScreenScript>()

    override suspend fun recognize(image: String, script: ScreenScript): List<TextSegment> {
        scripts += script
        error?.let { throw it }
        return image.lines().filter { it.isNotBlank() }.mapIndexed { i, text -> TextSegment(i, text, Rect()) }
    }

    override fun close() = Unit
}
