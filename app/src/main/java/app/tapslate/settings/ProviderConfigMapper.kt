package app.tapslate.settings

import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.TranslationProvider

/*
 * The one place that maps the flat Settings fields to and from a provider's ProviderConfig.
 * Temporary: refactoring step 4 stores each provider's config under its own keys and
 * deletes this file.
 */

/** Flat settings field → ProviderConfig key. */
private fun Settings.flatValues(): Map<String, String?> = mapOf(
    "model" to model,
    "baseUrl" to baseUrl,
    "targetLanguage" to targetLanguage,
    "source" to offlineSourceLanguage,
    "target" to offlineTargetLanguage,
    "wifiOnly" to offlineWifiOnly?.toString(),
)

/** [provider]'s config: its defaults, overridden by the saved values for the keys it uses. */
fun Settings.configFor(provider: TranslationProvider): ProviderConfig {
    val defaults = provider.defaultConfig.values
    val saved = flatValues().filterKeys { it in defaults }.mapNotNull { (k, v) -> v?.let { k to it } }
    return ProviderConfig(defaults + saved)
}

/** These settings with [providerId] selected and the flat fields that [config] holds updated. */
fun Settings.withConfig(providerId: String, config: ProviderConfig): Settings {
    val v = config.values
    return copy(
        providerId = providerId,
        model = v["model"] ?: model,
        baseUrl = v["baseUrl"] ?: baseUrl,
        targetLanguage = v["targetLanguage"] ?: targetLanguage,
        offlineSourceLanguage = v["source"] ?: offlineSourceLanguage,
        offlineTargetLanguage = v["target"] ?: offlineTargetLanguage,
        offlineWifiOnly = v["wifiOnly"]?.toBooleanStrictOrNull() ?: offlineWifiOnly,
    )
}

/**
 * These settings after the user picked another provider: model and base URL belonged to
 * the previous provider, so they go back to [provider]'s defaults; other values are kept.
 */
fun Settings.switchedTo(provider: TranslationProvider): Settings {
    val cleared = copy(providerId = provider.id, model = null, baseUrl = null)
    return cleared.withConfig(provider.id, cleared.configFor(provider))
}
