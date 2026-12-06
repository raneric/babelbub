package app.babelbub.translate

import app.babelbub.core.PerfLog
import app.babelbub.layout.ParagraphMerger
import app.babelbub.ocr.TextRecognizer
import app.babelbub.provider.ProviderRegistry
import app.babelbub.settings.AppSettings
import app.babelbub.settings.SettingsStore
import kotlinx.coroutines.flow.first

/**
 * What happens when the bubble is tapped, once the screen is captured:
 * OCR on the phone → lines grouped into paragraphs → the selected provider translates → typed result.
 * Pure coroutine code behind interfaces, so it is tested on the JVM.
 *
 * Generic over the screenshot type [I] (`Bitmap` on the phone) for the same reason.
 *
 * @param recycle frees a screenshot once it has been read
 * @param cache translations already made; paragraphs found there aren't sent to the provider again
 */
class TranslateScreenUseCase<I : Any>(
    private val settings: SettingsStore,
    private val registry: ProviderRegistry,
    private val recognizer: TextRecognizer<I>,
    private val recycle: (I) -> Unit,
    private val cache: TranslationCache = TranslationCache(),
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
        val ocrMs: Long
        try {
            app = settings.appSettings.first()
            val (lines, ms) = PerfLog.timed { recognizer.recognize(image, app.screenScript) }
            ocrMs = ms
            segments = ParagraphMerger.merge(lines, app.screenScript.joinsWithoutSpace)
            PerfLog.log("OCR ${ocrMs} ms: ${lines.size} lines → ${segments.size} paragraphs")
        } finally {
            recycle(image)
        }
        if (segments.isEmpty()) return Result.NoText

        val provider = registry.byId(app.providerId)
        val config = settings.providerConfig(provider).first()
        val key = if (provider.needsApiKey) settings.apiKey(provider.id) else null
        if (key == null && provider.requiresApiKey(config)) return Result.MissingApiKey
        val translator = CachingTranslator(
            delegate = provider.createTranslator(config, key),
            cache = cache,
            scope = TranslationCache.scopeOf(provider.id, config.values),
        )
        val (translations, translateMs) = PerfLog.timed { translator.translate(segments) }
        PerfLog.log("Translate ${translateMs} ms with ${provider.id} (OCR ${ocrMs} ms before it)")
        return Result.Translated(segments, translations)
    }
}
