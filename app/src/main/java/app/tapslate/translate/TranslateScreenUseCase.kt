package app.tapslate.translate

import app.tapslate.layout.ParagraphMerger
import app.tapslate.ocr.TextRecognizer
import app.tapslate.provider.ProviderRegistry
import app.tapslate.settings.AppSettings
import app.tapslate.settings.SettingsStore
import kotlinx.coroutines.flow.first

/**
 * What happens when the bubble is tapped, once the screen is captured:
 * OCR on the phone → lines grouped into paragraphs → the selected provider translates → typed result.
 * Pure coroutine code behind interfaces, so it is tested on the JVM.
 *
 * Generic over the screenshot type [I] (`Bitmap` on the phone) for the same reason.
 *
 * @param recycle frees a screenshot once it has been read
 */
class TranslateScreenUseCase<I : Any>(
    private val settings: SettingsStore,
    private val registry: ProviderRegistry,
    private val recognizer: TextRecognizer<I>,
    private val recycle: (I) -> Unit,
) {
    sealed interface Result {
        data class Translated(val segments: List<TextSegment>, val translations: Map<Int, String>) : Result
        /** No screenshot yet. */
        data object NoFrame : Result
        data object NoText : Result
        /** The selected provider's settings require an API key and none is saved. */
        data object MissingApiKey : Result
    }

    /** Takes ownership of [image] and recycles it. Throws provider/network errors. */
    suspend operator fun invoke(image: I?): Result {
        if (image == null) return Result.NoFrame

        val app: AppSettings
        val segments: List<TextSegment>
        try {
            app = settings.appSettings.first()
            val lines = recognizer.recognize(image, app.screenScript)
            segments = ParagraphMerger.merge(lines, app.screenScript.joinsWithoutSpace)
        } finally {
            recycle(image)
        }
        if (segments.isEmpty()) return Result.NoText

        val provider = registry.byId(app.providerId)
        val config = settings.providerConfig(provider).first()
        val key = if (provider.needsApiKey) settings.apiKey(provider.id) else null
        if (key == null && provider.requiresApiKey(config)) return Result.MissingApiKey
        val translations = provider.createTranslator(config, key).translate(segments)
        return Result.Translated(segments, translations)
    }
}
