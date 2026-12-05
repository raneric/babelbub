package app.babelbub.feature.setup

import app.babelbub.provider.ProviderRegistry
import app.babelbub.provider.Requirement
import app.babelbub.settings.SettingsStore
import kotlinx.coroutines.flow.first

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
 *   [app.babelbub.provider.TranslationProvider.missingRequirement]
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

/**
 * [startBlocker] for the saved settings, for starting without the setup screen
 * (e.g. from the Quick Settings tile). Unsaved edits on the setup screen are not seen.
 */
suspend fun savedStartBlocker(
    settings: SettingsStore,
    registry: ProviderRegistry,
    overlayGranted: Boolean,
): StartBlocker? {
    if (!overlayGranted) return StartBlocker.OverlayPermission
    val provider = registry.byId(settings.appSettings.first().providerId)
    val config = settings.providerConfig(provider).first()
    val requirement = provider.missingRequirement(config, settings.hasApiKey(provider.id))
    return startBlocker(loaded = true, overlayGranted = true, providerRequirement = requirement)
}
