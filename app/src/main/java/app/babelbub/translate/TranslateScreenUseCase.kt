package app.babelbub.translate

import app.babelbub.layout.OcrLine
import app.babelbub.layout.ParagraphMerger
import app.babelbub.ocr.ScreenScript
import app.babelbub.ocr.TextRecognizer
import app.babelbub.price.PriceChip
import app.babelbub.price.PriceConverter
import app.babelbub.price.PriceOutcome
import app.babelbub.price.PriceParser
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
 * @param prices finds prices in the OCR lines and converts them; null leaves prices alone
 */
class TranslateScreenUseCase<I : Any>(
    private val settings: SettingsStore,
    private val registry: ProviderRegistry,
    private val recognizer: TextRecognizer<I>,
    private val recycle: (I) -> Unit,
    private val cache: TranslationCache = TranslationCache(),
    private val prices: PriceConverter? = null,
) {
    sealed interface Result {
        /**
         * @param prices converted prices to draw next to the originals
         * @param ratesMissing prices were found but no exchange rates are saved yet
         */
        data class Translated(
            val segments: List<TextSegment>,
            val translations: Map<Int, String>,
            val prices: List<PriceChip> = emptyList(),
            val ratesMissing: Boolean = false,
        ) : Result
        /** No screenshot yet. */
        data object NoFrame : Result
        data object NoText : Result
        /** The selected provider's settings require an API key and none is saved. */
        data object MissingApiKey : Result
    }

    /**
     * Takes ownership of [image] and recycles it. Throws provider/network errors.
     *
     * @param onPrices called before translating when converted prices were found, with an
     *   early result that has the prices but no translations yet, so they can be shown
     *   while the provider works. Not called when there are no prices.
     */
    suspend operator fun invoke(image: I?, onPrices: suspend (Result.Translated) -> Unit = {}): Result {
        if (image == null) return Result.NoFrame

        val app: AppSettings
        val lines: List<OcrLine>
        val segments: List<TextSegment>
        try {
            app = settings.appSettings.first()
            lines = recognizer.recognize(image, app.screenScript)
            segments = ParagraphMerger.merge(lines, app.screenScript.joinsWithoutSpace)
        } finally {
            recycle(image)
        }
        if (segments.isEmpty()) return Result.NoText

        // On the phone, no network: rates come from the last download.
        val priceOutcome = prices?.convert(lines, settings.priceSettings.first(), sourceCurrency(app.screenScript))
            ?: PriceOutcome.NONE
        if (priceOutcome.chips.isNotEmpty()) {
            onPrices(Result.Translated(segments, emptyMap(), priceOutcome.chips, priceOutcome.ratesMissing))
        }

        // "¥726" or "約$49.71" has nothing to translate: don't pay a provider for it.
        val toTranslate = segments.filterNot { PriceParser.isPriceOnly(it.text) }
        if (toTranslate.isEmpty()) {
            return Result.Translated(segments, emptyMap(), priceOutcome.chips, priceOutcome.ratesMissing)
        }

        val provider = registry.byId(app.providerId)
        val config = settings.providerConfig(provider).first()
        val key = if (provider.needsApiKey) settings.apiKey(provider.id) else null
        if (key == null && provider.requiresApiKey(config)) return Result.MissingApiKey
        val translator = CachingTranslator(
            delegate = provider.createTranslator(config, key),
            cache = cache,
            scope = TranslationCache.scopeOf(provider.id, config.values),
        )
        val translations = translator.translate(toTranslate)
        return Result.Translated(segments, translations, priceOutcome.chips, priceOutcome.ratesMissing)
    }

    private companion object {
        /** "¥" on a Japanese screen is yen; everywhere else this app is used, it's yuan. */
        fun sourceCurrency(script: ScreenScript) = if (script == ScreenScript.JAPANESE) "JPY" else "CNY"
    }
}
