package app.babelbub.provider

import androidx.compose.runtime.Composable
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.offline.LanguagePackUi
import app.babelbub.translate.Translator

/**
 * One way to translate: a cloud AI API or on-device ML Kit. Each provider owns its
 * settings UI, its readiness rules and its [Translator], so adding a provider means
 * one new class plus one line in [ProviderRegistry].
 */
interface TranslationProvider {
    /** Stable id persisted in settings. Must equal the old enum name (GEMINI, OPENAI_COMPATIBLE, ANTHROPIC, OFFLINE). */
    val id: String
    val label: String
    /** Whether the provider takes an API key at all (shows the field, saves what is typed). */
    val needsApiKey: Boolean
    val defaultConfig: ProviderConfig

    /**
     * Whether [config] can't work without a key. Defaults to [needsApiKey]; a provider pointed at
     * a local server (e.g. Ollama) may take a key but not require one.
     */
    fun requiresApiKey(config: ProviderConfig): Boolean = needsApiKey

    /**
     * First missing requirement, or null when ready.
     * @param hasApiKey a key is saved, or typed on screen (Start saves it first)
     */
    suspend fun missingRequirement(config: ProviderConfig, hasApiKey: Boolean): Requirement?

    /** [apiKey] may be null only when [requiresApiKey] is false. */
    fun createTranslator(config: ProviderConfig, apiKey: String?): Translator

    /** Clean-up applied before [config] is saved, e.g. dropping a trailing slash from a URL. */
    fun normalize(config: ProviderConfig): ProviderConfig = config

    /**
     * The screen script to switch OCR to after the user changed [old] to [new], or null to
     * leave it. Lets a provider that knows the screen's language pick the OCR model.
     */
    fun screenScriptAfterChange(old: ProviderConfig, new: ProviderConfig): ScreenScript? = null

    /**
     * The provider's own settings fields.
     *
     * A `@Composable` on the interface is a deliberate, pragmatic choice for a single-module
     * app: each provider stays self-contained. Screen-owned state a provider's fields need
     * (the typed API key, language pack downloads) comes in through [ui].
     */
    @Composable
    fun ConfigSection(config: ProviderConfig, onChange: (ProviderConfig) -> Unit, ui: ProviderUiContext)
}

/** What a provider still needs before Start is allowed. The setup screen turns each into a hint. */
sealed interface Requirement {
    /** The base URL doesn't parse, or uses plain http for an internet host. */
    data object BaseUrl : Requirement
    data object ApiKey : Requirement
    data object Model : Requirement
    data object TargetLanguage : Requirement
    /** The language pack for [code] isn't on the phone. */
    data class LanguagePack(val code: String) : Requirement
}

/** The API key text field: typed value, whether one is saved, and the change callback. */
data class ApiKeyField(
    val value: String,
    val hasSaved: Boolean,
    val onChange: (String) -> Unit,
)

/**
 * Screen-owned state that a provider's [TranslationProvider.ConfigSection] may need. It lives
 * in the setup screen's ViewModel (not in the provider) because it is screen state.
 * Cloud providers use [apiKey]; the offline provider uses [languagePacks]. Each provider
 * ignores what it doesn't need. A future provider needing new screen state adds a field here.
 */
data class ProviderUiContext(
    val apiKey: ApiKeyField,
    val languagePacks: LanguagePackUi,
)
