package app.babelbub.provider.offline

import app.babelbub.core.await
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.Translator as MlKitTranslator

/**
 * Keeps ML Kit clients alive between taps so the model isn't reloaded each time.
 * One instance per app, owned by [app.babelbub.core.AppContainer]; [closeAll] when the bubble stops.
 */
class OfflineEngines {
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
