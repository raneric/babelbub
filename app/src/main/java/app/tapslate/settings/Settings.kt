package app.tapslate.settings

enum class Provider(
    val label: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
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
}

data class Settings(
    val provider: Provider = Provider.GEMINI,
    val model: String = provider.defaultModel,
    val baseUrl: String = provider.defaultBaseUrl,
    val targetLanguage: String = "English",
)
