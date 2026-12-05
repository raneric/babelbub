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
) {
    companion object {
        const val AUTO_DETECT = "auto"
    }
}
