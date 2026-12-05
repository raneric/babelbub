package app.tapslate.feature.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapslate.provider.offline.LanguagePackRepository
import app.tapslate.settings.Provider
import app.tapslate.settings.ScreenScript
import app.tapslate.settings.Settings
import app.tapslate.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns the setup screen's state: loads and saves settings, the API key and the offline
 * language packs, and decides whether Start is allowed. Survives rotation.
 *
 * Built by [SetupViewModelFactory] from the app's [app.tapslate.core.AppContainer].
 *
 * @param running whether the bubble is on, e.g. `OverlayService.running`
 */
class SetupViewModel(
    private val settings: SettingsStore,
    private val packs: LanguagePackRepository,
    running: StateFlow<Boolean>,
) : ViewModel() {

    // Intents update this synchronously, so text fields never see a stale value.
    private val ui = MutableStateFlow(SetupUiState(running = running.value))

    val state: StateFlow<SetupUiState> = ui.asStateFlow()

    init {
        viewModelScope.launch {
            running.collect { r -> ui.update { it.copy(running = r) } }
        }
        viewModelScope.launch {
            val s = settings.settings.first()
            val hasKey = settings.hasApiKey(s.provider)
            ui.update {
                it.copy(
                    loaded = true,
                    provider = s.provider,
                    model = s.model,
                    baseUrl = s.baseUrl,
                    targetLanguage = s.targetLanguage,
                    hasSavedKey = hasKey,
                    screenScript = s.screenScript,
                    offline = it.offline.copy(
                        source = s.offlineSourceLanguage,
                        target = s.offlineTargetLanguage,
                        wifiOnly = s.offlineWifiOnly,
                    ),
                )
            }
            if (s.provider.isOnDevice) refreshPacks()
        }
    }

    fun onOverlayPermissionChanged(granted: Boolean) = ui.update { it.copy(overlayGranted = granted) }

    /** Switching provider starts from its defaults and forgets the typed key, like before. */
    fun onProviderSelected(provider: Provider) {
        if (ui.value.provider == provider) return
        ui.update {
            it.copy(
                provider = provider,
                model = provider.defaultModel,
                baseUrl = provider.defaultBaseUrl,
                apiKeyInput = "",
            )
        }
        if (!ui.value.loaded) return
        viewModelScope.launch {
            val hasKey = settings.hasApiKey(provider)
            ui.update { if (it.provider == provider) it.copy(hasSavedKey = hasKey) else it }
            if (provider.isOnDevice) refreshPacks()
        }
    }

    fun onModelChanged(value: String) = ui.update { it.copy(model = value) }
    fun onBaseUrlChanged(value: String) = ui.update { it.copy(baseUrl = value) }
    fun onApiKeyChanged(value: String) = ui.update { it.copy(apiKeyInput = value) }
    fun onTargetLanguageChanged(value: String) = ui.update { it.copy(targetLanguage = value) }
    fun onScreenScriptSelected(script: ScreenScript) = ui.update { it.copy(screenScript = script) }

    fun onOfflineSourceChanged(code: String) = ui.update {
        it.copy(
            offline = it.offline.copy(source = code),
            // A known source language tells us which OCR model to use.
            screenScript = if (code == Settings.AUTO_DETECT) it.screenScript else ScreenScript.forLanguage(code),
        )
    }

    fun onOfflineTargetChanged(code: String) = updateOffline { copy(target = code) }
    fun onWifiOnlyChanged(wifiOnly: Boolean) = updateOffline { copy(wifiOnly = wifiOnly) }

    fun onDownloadPack(code: String) {
        val offline = ui.value.offline
        if (code in offline.downloading) return
        updateOffline { copy(error = null, downloading = downloading + code) }
        viewModelScope.launch {
            try {
                packs.download(code, offline.wifiOnly)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateOffline { copy(error = OfflineError.DownloadFailed(code, e.message ?: "")) }
            } finally {
                updateOffline { copy(downloading = downloading - code) }
            }
            refreshPacks()
        }
    }

    fun onDeletePack(code: String) {
        updateOffline { copy(error = null) }
        viewModelScope.launch {
            try {
                packs.delete(code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateOffline { copy(error = e.message?.let { OfflineError.Other(it) }) }
            }
            refreshPacks()
        }
    }

    /** The Save button: persists everything and shows "Saved". */
    fun save() {
        viewModelScope.launch {
            saveAll()
            ui.update { it.copy(savedMessageVisible = true) }
        }
    }

    /**
     * The Start button: saves first so the bubble uses what is on screen, not the last
     * saved settings, then calls [onSaved].
     */
    fun saveThen(onSaved: () -> Unit) {
        viewModelScope.launch {
            saveAll()
            onSaved()
        }
    }

    private suspend fun saveAll() {
        val s = ui.value
        settings.save(
            Settings(
                provider = s.provider,
                model = s.model,
                baseUrl = s.baseUrl,
                targetLanguage = s.targetLanguage,
                offlineSourceLanguage = s.offline.source,
                offlineTargetLanguage = s.offline.target,
                offlineWifiOnly = s.offline.wifiOnly,
                screenScript = s.screenScript,
            ),
        )
        if (s.provider.requiresApiKey && s.apiKeyInput.isNotBlank()) {
            settings.saveApiKey(s.provider, s.apiKeyInput)
            ui.update { it.copy(apiKeyInput = "", hasSavedKey = true) }
        }
    }

    /** Re-reads the packs on the phone; on failure says why instead of silently disabling Start. */
    private suspend fun refreshPacks() {
        try {
            val downloaded = packs.downloaded()
            updateOffline { copy(downloaded = downloaded) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateOffline {
                copy(
                    downloaded = emptySet(),
                    error = OfflineError.PacksCheckFailed(e.message ?: e.javaClass.simpleName),
                )
            }
        }
    }

    private fun updateOffline(change: OfflineUiState.() -> OfflineUiState) =
        ui.update { it.copy(offline = it.offline.change()) }
}
