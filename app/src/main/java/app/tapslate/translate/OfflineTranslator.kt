package app.tapslate.translate

import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import app.tapslate.core.await
import app.tapslate.provider.offline.LanguagePackRepository
import app.tapslate.settings.Settings
import com.google.mlkit.nl.translate.Translator as MlKitTranslator

/**
 * Translates fully on the phone with ML Kit. Never downloads anything by itself:
 * language packs are managed from the settings screen, so a tap never starts a
 * 30 MB download on mobile data.
 *
 * @param sourceLanguage ML Kit language code, or [Settings.AUTO_DETECT]
 * @param targetLanguage ML Kit language code
 * @param packs where to check which language packs are on the phone
 */
class OfflineTranslator(
    private val sourceLanguage: String,
    private val targetLanguage: String,
    private val packs: LanguagePackRepository,
) : Translator {

    /** Ignores [targetLanguage] from the caller: offline mode uses its own language code. */
    override suspend fun translate(segments: List<TextSegment>, targetLanguage: String): Map<Int, String> {
        val texts = segments.associate { it.id to it.text }
        val fixedSource = sourceLanguage.takeUnless { it == Settings.AUTO_DETECT }
        val plan = if (fixedSource != null) {
            OfflinePlanner.plan(texts, this.targetLanguage, fixedSource)
        } else {
            val detected = segments
                .filter { it.text.length >= OfflinePlanner.MIN_CHARS_TO_DETECT }
                .associate { it.id to OfflineEngines.identify(it.text) }
            val dominant = OfflineEngines.identify(segments.joinToString("\n") { it.text })
            OfflinePlanner.plan(texts, this.targetLanguage, null, detected, dominant)
        }

        if (plan.groups.isEmpty()) {
            if (plan.unchanged.isEmpty()) {
                throw OfflineTranslationException("Couldn't tell the screen's language. Pick it in Tapslate.")
            }
            val name = OfflineModels.displayName(this.targetLanguage)
            throw OfflineTranslationException("This screen is already in $name.")
        }

        val available = packs.downloaded()
        val missing = (plan.groups.keys + this.targetLanguage).filterNot { it in available }
        val translatable = plan.groups.filterKeys { it in available && this.targetLanguage in available }
        if (translatable.isEmpty()) {
            val names = missing.joinToString { OfflineModels.displayName(it) }
            throw OfflineTranslationException("Download the $names language pack in Tapslate first.")
        }

        val result = mutableMapOf<Int, String>()
        for ((source, ids) in translatable) {
            val client = OfflineEngines.translator(source, this.targetLanguage)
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

/**
 * Keeps ML Kit clients alive between taps so the model isn't reloaded each time.
 * [closeAll] when the bubble stops.
 */
object OfflineEngines {
    private val translators = mutableMapOf<Pair<String, String>, MlKitTranslator>()
    private var identifier: LanguageIdentifier? = null

    @Synchronized
    fun translator(source: String, target: String): MlKitTranslator =
        translators.getOrPut(source to target) {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(source)
                    .setTargetLanguage(target)
                    .build(),
            )
        }

    @Synchronized
    private fun identifier(): LanguageIdentifier =
        identifier ?: LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.5f).build(),
        ).also { identifier = it }

    /** Returns an ML Kit translate language code, or null if unsure or unsupported. */
    suspend fun identify(text: String): String? {
        val tag = identifier().identifyLanguage(text).await()
        if (tag == "und") return null
        return TranslateLanguage.fromLanguageTag(tag)
    }

    @Synchronized
    fun closeAll() {
        translators.values.forEach { it.close() }
        translators.clear()
        identifier?.close()
        identifier = null
    }
}
