package app.tapslate.settings

enum class Provider(
    val label: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    /** True when translation runs on the phone with ML Kit: no API key, model or URL. */
    val isOnDevice: Boolean = false,
) {
    GEMINI(
        label = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
    ),
    OPENAI_COMPATIBLE(
        label = "OpenAI-compatible",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
    ),
    ANTHROPIC(
        label = "Anthropic",
        defaultModel = "claude-haiku-5-5",
        defaultBaseUrl = "https://api.anthropic.com/v1",
    ),
    OFFLINE(
        label = "Offline (on-device)",
        defaultModel = "",
        defaultBaseUrl = "",
        isOnDevice = true,
    ),
    ;

    val requiresApiKey: Boolean get() = !isOnDevice
}

/** Writing system of the text on screen; picks the ML Kit OCR model. */
enum class ScreenScript(val label: String) {
    LATIN("Latin (English, French, Spanish…)"),
    CHINESE("Chinese 中文"),
    JAPANESE("Japanese 日本語"),
    KOREAN("Korean 한국어"),
    DEVANAGARI("Devanagari हिन्दी"),
    ;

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

data class Settings(
    val provider: Provider = Provider.GEMINI,
    val model: String = provider.defaultModel,
    val baseUrl: String = provider.defaultBaseUrl,
    val targetLanguage: String = "English",
    /** Offline mode: ML Kit language code of the screen text, or [AUTO_DETECT]. */
    val offlineSourceLanguage: String = AUTO_DETECT,
    /** Offline mode: ML Kit language code to translate into. */
    val offlineTargetLanguage: String = "en",
    /** Offline mode: only download language packs over Wi-Fi. */
    val offlineWifiOnly: Boolean = true,
    /** Used by every provider: the OCR runs on the phone before translation. */
    val screenScript: ScreenScript = ScreenScript.LATIN,
) {
    companion object {
        const val AUTO_DETECT = "auto"
    }
}
