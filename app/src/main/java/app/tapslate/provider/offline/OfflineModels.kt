package app.tapslate.provider.offline

import com.google.mlkit.nl.translate.TranslateLanguage
import java.util.Locale

/** One language ML Kit can translate offline. */
data class OfflineLanguage(val code: String, val name: String)

/**
 * Pure helpers about the languages ML Kit can translate offline.
 * Listing, downloading and deleting packs is done by
 * [app.tapslate.provider.offline.LanguagePackRepository].
 */
object OfflineModels {
    /** Every language ML Kit supports, sorted by display name in the phone's language. */
    val languages: List<OfflineLanguage> by lazy {
        TranslateLanguage.getAllLanguages()
            .map { OfflineLanguage(it, displayName(it)) }
            .sortedBy { it.name.lowercase() }
    }

    fun displayName(code: String): String {
        val locale = Locale.forLanguageTag(code)
        return locale.getDisplayName(Locale.getDefault())
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            .ifBlank { code }
    }
}
