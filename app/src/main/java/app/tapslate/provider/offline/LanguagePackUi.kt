package app.tapslate.provider.offline

/**
 * Language packs as the setup screen shows them. Download progress is screen state,
 * so it lives in the setup ViewModel and reaches the offline settings through
 * [app.tapslate.provider.ProviderUiContext].
 */
data class LanguagePackState(
    val downloaded: Set<String> = emptySet(),
    val downloading: Set<String> = emptySet(),
    val error: OfflineError? = null,
)

/** [LanguagePackState] plus what the offline settings can ask for. */
data class LanguagePackUi(
    val state: LanguagePackState,
    val onDownload: (code: String, wifiOnly: Boolean) -> Unit,
    val onDelete: (code: String) -> Unit,
)

/** Offline-mode errors, typed so the ViewModel needs no `Context`; the UI maps them to strings. */
sealed interface OfflineError {
    /** Couldn't list the packs on the phone, usually because Google Play services is missing. */
    data class PacksCheckFailed(val detail: String) : OfflineError
    data class DownloadFailed(val code: String, val detail: String) : OfflineError
    /** Any other failure, shown as is. */
    data class Other(val detail: String) : OfflineError
}
