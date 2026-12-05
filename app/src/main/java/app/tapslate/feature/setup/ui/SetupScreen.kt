package app.tapslate.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapslate.R
import app.tapslate.feature.setup.OfflineUiState
import app.tapslate.feature.setup.SetupUiState
import app.tapslate.feature.setup.SetupViewModel
import app.tapslate.settings.Provider
import app.tapslate.settings.ScreenScript
import app.tapslate.ui.theme.TapslateTheme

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
        onGrantOverlay = onGrantOverlay,
        onProviderSelected = viewModel::onProviderSelected,
        cloud = CloudFields(
            model = state.model,
            onModel = viewModel::onModelChanged,
            baseUrl = state.baseUrl,
            onBaseUrl = viewModel::onBaseUrlChanged,
            apiKeyInput = state.apiKeyInput,
            hasSavedKey = state.hasSavedKey,
            onApiKey = viewModel::onApiKeyChanged,
            targetLanguage = state.targetLanguage,
            onTargetLanguage = viewModel::onTargetLanguageChanged,
        ),
        offlineActions = OfflineActions(
            onSource = viewModel::onOfflineSourceChanged,
            onTarget = viewModel::onOfflineTargetChanged,
            onWifiOnly = viewModel::onWifiOnlyChanged,
            onDownload = viewModel::onDownloadPack,
            onDelete = viewModel::onDeletePack,
        ),
        onScreenScriptSelected = viewModel::onScreenScriptSelected,
        onSave = viewModel::save,
        onStart = { viewModel.saveThen(onStart) },
        onStop = onStop,
    )
}

/** The whole setup screen. Stateless: everything comes from [state] and the callbacks. */
@Composable
fun SetupScreen(
    state: SetupUiState,
    onGrantOverlay: () -> Unit,
    onProviderSelected: (Provider) -> Unit,
    cloud: CloudFields,
    offlineActions: OfflineActions,
    onScreenScriptSelected: (ScreenScript) -> Unit,
    onSave: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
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
                provider = state.provider,
                onProviderSelected = onProviderSelected,
                cloud = cloud,
                offline = state.offline,
                offlineActions = offlineActions,
            ) {
                ScreenScriptSection(selected = state.screenScript, onSelect = onScreenScriptSelected)
                Button(enabled = state.loaded, onClick = onSave) { Text(stringResource(R.string.save)) }
                if (state.savedMessageVisible) {
                    Text(stringResource(R.string.saved), color = MaterialTheme.colorScheme.primary)
                }
            }

            StartButton(
                running = state.running,
                blocker = state.startBlocker,
                onStart = onStart,
                onStop = onStop,
            )

            Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// region Previews

@Composable
private fun PreviewScreen(state: SetupUiState) {
    TapslateTheme {
        SetupScreen(
            state = state,
            onGrantOverlay = {},
            onProviderSelected = {},
            cloud = CloudFields(
                model = state.model, onModel = {},
                baseUrl = state.baseUrl, onBaseUrl = {},
                apiKeyInput = state.apiKeyInput, hasSavedKey = state.hasSavedKey, onApiKey = {},
                targetLanguage = state.targetLanguage, onTargetLanguage = {},
            ),
            offlineActions = OfflineActions({}, {}, {}, {}, {}),
            onScreenScriptSelected = {},
            onSave = {},
            onStart = {},
            onStop = {},
        )
    }
}

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun FreshInstallPreview() = PreviewScreen(
    SetupUiState(
        loaded = true,
        provider = Provider.GEMINI,
        model = Provider.GEMINI.defaultModel,
        baseUrl = Provider.GEMINI.defaultBaseUrl,
        targetLanguage = "English",
    ),
)

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun OfflineMissingPackPreview() = PreviewScreen(
    SetupUiState(
        loaded = true,
        overlayGranted = true,
        provider = Provider.OFFLINE,
        offline = OfflineUiState(source = "fr", target = "en", downloaded = setOf("en")),
    ),
)

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun ReadyPreview() = PreviewScreen(
    SetupUiState(
        loaded = true,
        overlayGranted = true,
        provider = Provider.ANTHROPIC,
        model = Provider.ANTHROPIC.defaultModel,
        baseUrl = Provider.ANTHROPIC.defaultBaseUrl,
        targetLanguage = "English",
        hasSavedKey = true,
        savedMessageVisible = true,
    ),
)

// endregion
