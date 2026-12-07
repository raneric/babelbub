package app.babelbub.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.babelbub.R
import app.babelbub.feature.setup.SetupUiState
import app.babelbub.feature.setup.SetupViewModel
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ApiKeyField
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.ProviderRegistry
import app.babelbub.provider.ProviderUiContext
import app.babelbub.provider.Requirement
import app.babelbub.provider.TranslationProvider
import app.babelbub.provider.cloud.anthropic.AnthropicProvider
import app.babelbub.provider.cloud.gemini.GeminiProvider
import app.babelbub.provider.cloud.openai.OpenAiCompatibleProvider
import app.babelbub.provider.offline.LanguagePackRepository
import app.babelbub.provider.offline.LanguagePackState
import app.babelbub.provider.offline.LanguagePackUi
import app.babelbub.provider.offline.OfflineEngines
import app.babelbub.provider.offline.OfflineProvider
import app.babelbub.ui.theme.BabelbubTheme

/** Connects [SetupScreen] to its [SetupViewModel]. */
@Composable
fun SetupRoute(
    viewModel: SetupViewModel,
    onGrantOverlay: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SetupScreen(
        state = state,
        providers = viewModel.providers,
        onGrantOverlay = onGrantOverlay,
        onProviderSelected = viewModel::onProviderSelected,
        onConfigChange = viewModel::onConfigChanged,
        uiContext = ProviderUiContext(
            apiKey = ApiKeyField(state.apiKeyInput, state.hasSavedKey, viewModel::onApiKeyChanged),
            languagePacks = LanguagePackUi(state.languagePacks, viewModel::onDownloadPack, viewModel::onDeletePack),
        ),
        onScreenScriptSelected = viewModel::onScreenScriptSelected,
        onSave = viewModel::save,
        onStart = { viewModel.saveThen(onStart) },
        onStop = onStop,
        onClearCache = viewModel::clearCache,
        onPricesEnabledChange = viewModel::onPricesEnabledChanged,
        onPriceCurrencySelected = viewModel::onPriceCurrencySelected,
    )
}

/** The whole setup screen. Stateless: everything comes from [state] and the callbacks. */
@Composable
fun SetupScreen(
    state: SetupUiState,
    providers: List<TranslationProvider>,
    onGrantOverlay: () -> Unit,
    onProviderSelected: (String) -> Unit,
    onConfigChange: (ProviderConfig) -> Unit,
    uiContext: ProviderUiContext,
    onScreenScriptSelected: (ScreenScript) -> Unit,
    onSave: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onClearCache: () -> Unit,
    onPricesEnabledChange: (Boolean) -> Unit = {},
    onPriceCurrencySelected: (String) -> Unit = {},
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyMedium)

            PermissionCard(granted = state.overlayGranted, onGrant = onGrantOverlay)

            ProviderCard(
                providers = providers,
                selected = ProviderRegistry(providers).byId(state.providerId),
                onSelect = onProviderSelected,
                config = state.providerConfig,
                onConfigChange = onConfigChange,
                uiContext = uiContext,
            ) {
                ScreenScriptSection(selected = state.screenScript, onSelect = onScreenScriptSelected)
                Button(enabled = state.loaded, onClick = onSave) { Text(stringResource(R.string.save)) }
                if (state.savedMessageVisible) {
                    Text(stringResource(R.string.saved), color = MaterialTheme.colorScheme.primary)
                }
            }

            PricesCard(
                enabled = state.prices.enabled,
                currency = state.priceCurrency,
                onEnabledChange = onPricesEnabledChange,
                onCurrencySelected = onPriceCurrencySelected,
            )

            StartButton(
                running = state.running,
                blocker = state.startBlocker,
                onStart = onStart,
                onStop = onStop,
            )

            Text(stringResource(R.string.clear_cache_body), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onClearCache) { Text(stringResource(R.string.clear_cache)) }
            if (state.cacheClearedMessageVisible) {
                Text(stringResource(R.string.cache_cleared), color = MaterialTheme.colorScheme.primary)
            }

            Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// region Previews

/** Previews never touch ML Kit. */
private object PreviewPacks : LanguagePackRepository {
    override suspend fun downloaded() = setOf("en")
    override suspend fun download(code: String, wifiOnly: Boolean) = Unit
    override suspend fun delete(code: String) = Unit
}

private val previewProviders: List<TranslationProvider> = listOf(
    GeminiProvider(),
    OpenAiCompatibleProvider(),
    AnthropicProvider(),
    OfflineProvider(PreviewPacks, OfflineEngines()),
)

@Composable
private fun PreviewScreen(state: SetupUiState) {
    BabelbubTheme {
        SetupScreen(
            state = state,
            providers = previewProviders,
            onGrantOverlay = {},
            onProviderSelected = {},
            onConfigChange = {},
            uiContext = ProviderUiContext(
                apiKey = ApiKeyField(state.apiKeyInput, state.hasSavedKey) {},
                languagePacks = LanguagePackUi(state.languagePacks, { _, _ -> }, {}),
            ),
            onScreenScriptSelected = {},
            onSave = {},
            onStart = {},
            onStop = {},
            onClearCache = {},
        )
    }
}

private fun previewState(providerIndex: Int) = previewProviders[providerIndex].let {
    SetupUiState(loaded = true, providerId = it.id, providerConfig = it.defaultConfig)
}

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun FreshInstallPreview() = PreviewScreen(
    previewState(0).copy(providerRequirement = Requirement.ApiKey),
)

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun OfflineMissingPackPreview() = PreviewScreen(
    previewState(3).let {
        it.copy(
            overlayGranted = true,
            providerConfig = it.providerConfig.with(OfflineProvider.SOURCE, "fr"),
            languagePacks = LanguagePackState(downloaded = setOf("en")),
            providerRequirement = Requirement.LanguagePack("fr"),
        )
    },
)

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun ReadyPreview() = PreviewScreen(
    previewState(2).copy(overlayGranted = true, hasSavedKey = true, savedMessageVisible = true),
)

// endregion
