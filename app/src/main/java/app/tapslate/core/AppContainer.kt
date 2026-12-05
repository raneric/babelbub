package app.tapslate.core

import android.content.Context
import app.tapslate.provider.ProviderRegistry
import app.tapslate.provider.cloud.anthropic.AnthropicProvider
import app.tapslate.provider.cloud.gemini.GeminiProvider
import app.tapslate.provider.cloud.openai.OpenAiCompatibleProvider
import app.tapslate.provider.offline.LanguagePackRepository
import app.tapslate.provider.offline.MlKitLanguagePackRepository
import app.tapslate.provider.offline.OfflineProvider
import app.tapslate.settings.SettingsRepository
import app.tapslate.settings.settingsDataStore

/**
 * Manual dependency injection: owns the app-wide singletons. No DI framework,
 * the app is small enough to wire by hand. Get it from [app.tapslate.TapslateApp.container].
 */
class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context.applicationContext.settingsDataStore)
    val languagePacks: LanguagePackRepository = MlKitLanguagePackRepository()

    /** Adding a provider = one new class + one entry here. The order is the chip order on screen. */
    val providerRegistry = ProviderRegistry(
        listOf(
            GeminiProvider(),
            OpenAiCompatibleProvider(),
            AnthropicProvider(),
            OfflineProvider(languagePacks),
        ),
    )
}
