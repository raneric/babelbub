package app.tapslate.feature.setup

import app.tapslate.provider.Requirement

/** Why the Start button is disabled. The UI turns each one into a hint. */
sealed interface StartBlocker {
    /** Settings are still loading; no hint is shown. */
    data object Loading : StartBlocker
    data object OverlayPermission : StartBlocker
    /** The selected provider isn't ready; see [requirement]. */
    data class Provider(val requirement: Requirement) : StartBlocker
}

/**
 * The single source of truth for whether Start is allowed.
 * Pure function; returns the first missing requirement in display order, or null when
 * Start is allowed.
 *
 * @param providerRequirement what the selected provider still needs, from
 *   [app.tapslate.provider.TranslationProvider.missingRequirement]
 */
fun startBlocker(
    loaded: Boolean,
    overlayGranted: Boolean,
    providerRequirement: Requirement?,
): StartBlocker? = when {
    !loaded -> StartBlocker.Loading
    !overlayGranted -> StartBlocker.OverlayPermission
    providerRequirement != null -> StartBlocker.Provider(providerRequirement)
    else -> null
}
