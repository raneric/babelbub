package app.babelbub.provider.offline

import app.babelbub.core.await
import app.babelbub.translate.TextSegment
import app.babelbub.translate.Translator

/**
 * Translates fully on the phone with ML Kit. Never downloads anything by itself:
 * language packs are managed from the settings screen, so a tap never starts a
 * 30 MB download on mobile data.
 *
 * @param sourceLanguage ML Kit language code, or [OfflineProvider.AUTO_DETECT]
 * @param targetLanguage ML Kit language code
 * @param packs where to check which language packs are on the phone
 * @param engines the ML Kit clients, kept between taps
 */
class OfflineTranslator(
    private val sourceLanguage: String,
    private val targetLanguage: String,
    private val packs: LanguagePackRepository,
    private val engines: OfflineEngines,
) : Translator {

    override suspend fun translate(segments: List<TextSegment>): Map<Int, String> {
        val texts = segments.associate { it.id to it.text }
        val fixedSource = sourceLanguage.takeUnless { it == OfflineProvider.AUTO_DETECT }
        val plan = if (fixedSource != null) {
            OfflinePlanner.plan(texts, this.targetLanguage, fixedSource)
        } else {
            val detected = segments
                .filter { it.text.length >= OfflinePlanner.MIN_CHARS_TO_DETECT }
                .associate { it.id to engines.identify(it.text) }
            val dominant = engines.identify(segments.joinToString("\n") { it.text })
            OfflinePlanner.plan(texts, this.targetLanguage, null, detected, dominant)
        }

        if (plan.groups.isEmpty()) {
            if (plan.unchanged.isEmpty()) {
                throw OfflineTranslationException("Couldn't tell the screen's language. Pick it in Babelbub.")
            }
            val name = OfflineModels.displayName(this.targetLanguage)
            throw OfflineTranslationException("This screen is already in $name.")
        }

        val available = packs.downloaded()
        val missing = (plan.groups.keys + this.targetLanguage).filterNot { it in available }
        val translatable = plan.groups.filterKeys { it in available && this.targetLanguage in available }
        if (translatable.isEmpty()) {
            val names = missing.joinToString { OfflineModels.displayName(it) }
            throw OfflineTranslationException("Download the $names language pack in Babelbub first.")
        }

        val result = mutableMapOf<Int, String>()
        for ((source, ids) in translatable) {
            val client = engines.translator(source, this.targetLanguage)
            for (id in ids) {
                result[id] = client.translate(texts.getValue(id)).await()
            }
        }
        // Segments already in the target language, in a language whose pack is missing,
        // or in an unknown language get no overlay: the original text stays visible.
        return result
    }
}

class OfflineTranslationException(message: String) : Exception(message)
