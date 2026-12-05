package app.babelbub.ocr

import com.google.mlkit.vision.text.TextRecognizerOptionsInterface
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Writing system of the text on screen. Each entry owns the ML Kit OCR model that reads it
 * and how its lines are joined, so adding a script touches only this file.
 *
 * @param joinsWithoutSpace CJK lines are joined without a space; Latin words need one
 */
enum class ScreenScript(val label: String, val joinsWithoutSpace: Boolean) {
    LATIN("Latin (English, French, Spanish…)", joinsWithoutSpace = false) {
        override fun options(): TextRecognizerOptionsInterface = TextRecognizerOptions.DEFAULT_OPTIONS
    },
    CHINESE("Chinese 中文", joinsWithoutSpace = true) {
        override fun options(): TextRecognizerOptionsInterface = ChineseTextRecognizerOptions.Builder().build()
    },
    JAPANESE("Japanese 日本語", joinsWithoutSpace = true) {
        override fun options(): TextRecognizerOptionsInterface = JapaneseTextRecognizerOptions.Builder().build()
    },
    KOREAN("Korean 한국어", joinsWithoutSpace = false) {
        override fun options(): TextRecognizerOptionsInterface = KoreanTextRecognizerOptions.Builder().build()
    },
    DEVANAGARI("Devanagari हिन्दी", joinsWithoutSpace = false) {
        override fun options(): TextRecognizerOptionsInterface = DevanagariTextRecognizerOptions.Builder().build()
    },
    ;

    /** Options for the ML Kit recognizer that reads this script. */
    abstract fun options(): TextRecognizerOptionsInterface

    companion object {
        /** The script an ML Kit language code is written in. */
        fun forLanguage(code: String): ScreenScript = when (code) {
            "zh" -> CHINESE
            "ja" -> JAPANESE
            "ko" -> KOREAN
            "hi", "mr", "ne" -> DEVANAGARI
            else -> LATIN
        }
    }
}
