package app.babelbub.feature.setup

import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.Requirement
import app.babelbub.provider.offline.LanguagePackState
import app.babelbub.settings.PriceSettings

/** Everything the setup screen renders. Immutable; produced by [SetupViewModel]. */
data class SetupUiState(
    /** Settings are loaded and the selected provider's readiness has been checked. */
    val loaded: Boolean = false,
    val overlayGranted: Boolean = false,
    val running: Boolean = false,
    val providerId: String = "",
    /** The selected provider's settings as shown on screen. */
    val providerConfig: ProviderConfig = ProviderConfig(emptyMap()),
    /** Typed but not saved yet. Kept in memory only: it's a secret. */
    val apiKeyInput: String = "",
    val hasSavedKey: Boolean = false,
    val screenScript: ScreenScript = ScreenScript.LATIN,
    val languagePacks: LanguagePackState = LanguagePackState(),
    /** What the selected provider still needs; computed by the ViewModel. */
    val providerRequirement: Requirement? = null,
    /** "Prices", saved as soon as they change. */
    val prices: PriceSettings = PriceSettings(),
    /** The currency "Prices" converts into: the chosen one, else the phone region's. */
    val priceCurrency: String = "USD",
    val savedMessageVisible: Boolean = false,
    val cacheClearedMessageVisible: Boolean = false,
) {
    /** Why Start is disabled, or null when it is allowed. */
    val startBlocker: StartBlocker?
        get() = startBlocker(loaded, overlayGranted, providerRequirement)

    val canStart: Boolean get() = startBlocker == null

    /** A saved key, or one typed on screen (Start saves it first). */
    val hasApiKey: Boolean get() = hasSavedKey || apiKeyInput.isNotBlank()
}
