package app.tapslate.core

import android.content.Context
import app.tapslate.provider.offline.LanguagePackRepository
import app.tapslate.provider.offline.MlKitLanguagePackRepository
import app.tapslate.settings.SettingsRepository

/**
 * Manual dependency injection: owns the app-wide singletons. No DI framework,
 * the app is small enough to wire by hand. Get it from [app.tapslate.TapslateApp.container].
 */
class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context.applicationContext)
    val languagePacks: LanguagePackRepository = MlKitLanguagePackRepository()
}
