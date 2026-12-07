package app.babelbub.feature.setup

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.babelbub.BabelbubApp
import app.babelbub.overlay.OverlayService

/**
 * Builds [SetupViewModel] from the app's [app.babelbub.core.AppContainer].
 * Kept apart from the ViewModel so it doesn't depend on the Android app class.
 */
val SetupViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as BabelbubApp
        SetupViewModel(
            settings = app.container.settingsRepository,
            registry = app.container.providerRegistry,
            packs = app.container.languagePacks,
            running = OverlayService.running,
            refreshRates = app.container::refreshRatesIfEnabled,
            clearTranslationCache = app.container.translationCache::clear,
        )
    }
}
