package app.tapslate.feature.setup

import app.tapslate.settings.Provider
import app.tapslate.settings.ScreenScript
import app.tapslate.settings.Settings

/** Everything the setup screen renders. Immutable; produced by [SetupViewModel]. */
data class SetupUiState(
    val loaded: Boolean = false,
    val overlayGranted: Boolean = false,
    val running: Boolean = false,
    val provider: Provider = Provider.GEMINI,
    val model: String = "",
    val baseUrl: String = "",
    val targetLanguage: String = "",
    /** Typed but not saved yet. Kept in memory only: it's a secret. */
    val apiKeyInput: String = "",
    val hasSavedKey: Boolean = false,
    val screenScript: ScreenScript = ScreenScript.LATIN,
    val offline: OfflineUiState = OfflineUiState(),
    val savedMessageVisible: Boolean = false,
) {
    /** Why Start is disabled, or null when it is allowed. */
    val startBlocker: StartBlocker?
        get() = startBlocker(
            loaded = loaded,
            overlayGranted = overlayGranted,
            onDevice = provider.isOnDevice,
            offlineSource = offline.source,
            offlineTarget = offline.target,
            downloadedPacks = offline.downloaded,
            hasKey = hasSavedKey,
            apiKeyInput = apiKeyInput,
            model = model,
            targetLanguage = targetLanguage,
        )

    val canStart: Boolean get() = startBlocker == null
}

/** Offline-mode settings and the language packs on the phone. */
data class OfflineUiState(
    /** ML Kit language code of the screen text, or [Settings.AUTO_DETECT]. */
    val source: String = Settings.AUTO_DETECT,
    val target: String = "en",
    val wifiOnly: Boolean = true,
    val downloaded: Set<String> = emptySet(),
    val downloading: Set<String> = emptySet(),
    val error: OfflineError? = null,
)

/** Offline-mode errors, typed so the ViewModel needs no `Context`; the UI maps them to strings. */
sealed interface OfflineError {
    /** Couldn't list the packs on the phone, usually because Google Play services is missing. */
    data class PacksCheckFailed(val detail: String) : OfflineError
    data class DownloadFailed(val code: String, val detail: String) : OfflineError
    /** Any other failure, shown as is. */
    data class Other(val detail: String) : OfflineError
}
