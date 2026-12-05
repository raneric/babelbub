package app.tapslate.feature.setup

import app.tapslate.settings.Settings

/** Why the Start button is disabled. The UI turns each one into a hint. */
sealed interface StartBlocker {
    /** Settings are still loading; no hint is shown. */
    data object Loading : StartBlocker
    data object OverlayPermission : StartBlocker
    /** Offline mode: the pack for [code] isn't on the phone. */
    data class LanguagePack(val code: String) : StartBlocker
    data object ApiKey : StartBlocker
    data object Model : StartBlocker
    data object TargetLanguage : StartBlocker
}

/**
 * The single source of truth for whether Start is allowed.
 * Pure function; returns the first missing requirement in display order, or null when
 * Start is allowed.
 *
 * @param hasKey an API key is already saved for the selected provider
 * @param apiKeyInput the key typed on screen but not saved yet (Start saves it first)
 */
fun startBlocker(
    loaded: Boolean,
    overlayGranted: Boolean,
    onDevice: Boolean,
    offlineSource: String,
    offlineTarget: String,
    downloadedPacks: Set<String>,
    hasKey: Boolean,
    apiKeyInput: String,
    model: String,
    targetLanguage: String,
): StartBlocker? = when {
    !loaded -> StartBlocker.Loading
    !overlayGranted -> StartBlocker.OverlayPermission
    // Offline: no API key needed, but the language packs must be on the phone.
    onDevice && offlineTarget !in downloadedPacks -> StartBlocker.LanguagePack(offlineTarget)
    onDevice && offlineSource != Settings.AUTO_DETECT && offlineSource !in downloadedPacks ->
        StartBlocker.LanguagePack(offlineSource)
    onDevice -> null
    !hasKey && apiKeyInput.isBlank() -> StartBlocker.ApiKey
    model.isBlank() -> StartBlocker.Model
    targetLanguage.isBlank() -> StartBlocker.TargetLanguage
    else -> null
}
