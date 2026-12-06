package app.babelbub.core

import android.content.Context
import android.graphics.Bitmap
import app.babelbub.ocr.MlKitTextRecognizer
import app.babelbub.provider.ProviderRegistry
import app.babelbub.provider.cloud.anthropic.AnthropicProvider
import app.babelbub.provider.cloud.gemini.GeminiProvider
import app.babelbub.provider.cloud.openai.OpenAiCompatibleProvider
import app.babelbub.provider.offline.LanguagePackRepository
import app.babelbub.provider.offline.MlKitLanguagePackRepository
import app.babelbub.provider.offline.OfflineEngines
import app.babelbub.provider.offline.OfflineProvider
import app.babelbub.settings.SettingsRepository
import app.babelbub.settings.settingsDataStore
import app.babelbub.translate.TranslateScreenUseCase
import app.babelbub.translate.TranslationCache

/**
 * Manual dependency injection: owns the app-wide singletons. No DI framework,
 * the app is small enough to wire by hand. Get it from [app.babelbub.BabelbubApp.container].
 */
class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context.applicationContext.settingsDataStore)
    val languagePacks: LanguagePackRepository = MlKitLanguagePackRepository()

    /** ML Kit translation clients; closed when the bubble stops. */
    val offlineEngines = OfflineEngines()

    /** ML Kit OCR; closed when the bubble stops. */
    val textRecognizer = MlKitTextRecognizer()

    /** Adding a provider = one new class + one entry here. The order is the chip order on screen. */
    val providerRegistry = ProviderRegistry(
        listOf(
            GeminiProvider(),
            OpenAiCompatibleProvider(),
            AnthropicProvider(),
            OfflineProvider(languagePacks, offlineEngines),
        ),
    )

    /**
     * Recent translations, in memory for as long as the app process lives, so it also
     * survives stopping and restarting the bubble. Cleared from the setup screen.
     */
    val translationCache = TranslationCache()

    val translateScreen = TranslateScreenUseCase(
        settings = settingsRepository,
        registry = providerRegistry,
        recognizer = textRecognizer,
        recycle = Bitmap::recycle,
        cache = translationCache,
    )
}
