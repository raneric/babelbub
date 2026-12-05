package app.tapslate.settings

import app.tapslate.ocr.ScreenScript

/**
 * Saved settings in their current flat layout. Provider-specific values are nullable:
 * null means "never saved", so the provider's default applies (see [configFor]).
 */
data class Settings(
    /** Id of the selected [app.tapslate.provider.TranslationProvider]. */
    val providerId: String = "GEMINI",
    val model: String? = null,
    val baseUrl: String? = null,
    val targetLanguage: String? = null,
    /** Offline mode: ML Kit language code of the screen text, or [AUTO_DETECT]. */
    val offlineSourceLanguage: String? = null,
    /** Offline mode: ML Kit language code to translate into. */
    val offlineTargetLanguage: String? = null,
    /** Offline mode: only download language packs over Wi-Fi. */
    val offlineWifiOnly: Boolean? = null,
    /** Used by every provider: the OCR runs on the phone before translation. */
    val screenScript: ScreenScript = ScreenScript.LATIN,
) {
    companion object {
        const val AUTO_DETECT = "auto"
    }
}
