package app.tapslate.provider.offline

import androidx.compose.runtime.Composable
import app.tapslate.ocr.ScreenScript
import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.ProviderUiContext
import app.tapslate.provider.Requirement
import app.tapslate.provider.TranslationProvider
import app.tapslate.provider.offline.ui.OfflineConfigSection
import app.tapslate.translate.Translator
import kotlinx.coroutines.CancellationException

/**
 * Translates on the phone with ML Kit: no API key, works offline once the language
 * packs are downloaded.
 *
 * Config keys: [SOURCE] (ML Kit code or [AUTO_DETECT]), [TARGET] (ML Kit code),
 * [WIFI_ONLY] ("true"/"false": only download packs over Wi-Fi).
 */
class OfflineProvider(
    private val packs: LanguagePackRepository,
    private val engines: OfflineEngines,
) : TranslationProvider {
    override val id = "OFFLINE"
    override val label = "Offline (on-device)"
    override val needsApiKey = false
    override val defaultConfig = ProviderConfig(
        mapOf(SOURCE to AUTO_DETECT, TARGET to "en", WIFI_ONLY to true.toString()),
    )

    /** Target pack first, then the source pack (unless auto-detect). */
    override suspend fun missingRequirement(config: ProviderConfig, hasApiKey: Boolean): Requirement? {
        val downloaded = try {
            packs.downloaded()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Play services missing: no pack can be used. The settings show why.
            emptySet()
        }
        val source = config[SOURCE]
        val target = config[TARGET]
        return when {
            target !in downloaded -> Requirement.LanguagePack(target)
            source != AUTO_DETECT && source !in downloaded -> Requirement.LanguagePack(source)
            else -> null
        }
    }

    override fun createTranslator(config: ProviderConfig, apiKey: String?): Translator =
        OfflineTranslator(config[SOURCE], config[TARGET], packs, engines)

    /** A known source language tells us which OCR model to use. */
    override fun screenScriptAfterChange(old: ProviderConfig, new: ProviderConfig): ScreenScript? {
        val source = new[SOURCE]
        if (source == old[SOURCE] || source == AUTO_DETECT) return null
        return ScreenScript.forLanguage(source)
    }

    @Composable
    override fun ConfigSection(config: ProviderConfig, onChange: (ProviderConfig) -> Unit, ui: ProviderUiContext) =
        OfflineConfigSection(config, onChange, ui.languagePacks)

    companion object {
        /** [SOURCE] value: detect the screen's language instead of a fixed one. */
        const val AUTO_DETECT = "auto"

        const val SOURCE = "source"
        const val TARGET = "target"
        const val WIFI_ONLY = "wifiOnly"

        fun wifiOnly(config: ProviderConfig): Boolean = config[WIFI_ONLY].toBooleanStrictOrNull() ?: true
    }
}
