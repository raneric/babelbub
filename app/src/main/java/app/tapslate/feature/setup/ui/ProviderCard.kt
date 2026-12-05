package app.tapslate.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.tapslate.R
import app.tapslate.feature.setup.OfflineUiState
import app.tapslate.settings.Provider

/** The cloud provider fields the user can edit, with their change callbacks. */
data class CloudFields(
    val model: String,
    val onModel: (String) -> Unit,
    val baseUrl: String,
    val onBaseUrl: (String) -> Unit,
    val apiKeyInput: String,
    val hasSavedKey: Boolean,
    val onApiKey: (String) -> Unit,
    val targetLanguage: String,
    val onTargetLanguage: (String) -> Unit,
)

/** What the offline section can ask for. */
data class OfflineActions(
    val onSource: (String) -> Unit,
    val onTarget: (String) -> Unit,
    val onWifiOnly: (Boolean) -> Unit,
    val onDownload: (String) -> Unit,
    val onDelete: (String) -> Unit,
)

/**
 * Step 2: provider chips, then the selected provider's fields.
 * [footer] is drawn at the bottom of the same card (screen text and Save).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderCard(
    provider: Provider,
    onProviderSelected: (Provider) -> Unit,
    cloud: CloudFields,
    offline: OfflineUiState,
    offlineActions: OfflineActions,
    footer: @Composable ColumnScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.step_provider_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.step_provider_body), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Provider.entries.forEach { p ->
                    FilterChip(
                        selected = provider == p,
                        onClick = { onProviderSelected(p) },
                        label = { Text(p.label) },
                    )
                }
            }
            if (provider.isOnDevice) {
                OfflineSection(
                    sourceLanguage = offline.source,
                    onSourceLanguage = offlineActions.onSource,
                    targetLanguage = offline.target,
                    onTargetLanguage = offlineActions.onTarget,
                    wifiOnly = offline.wifiOnly,
                    onWifiOnly = offlineActions.onWifiOnly,
                    downloaded = offline.downloaded,
                    downloading = offline.downloading,
                    error = offline.error,
                    onDownload = offlineActions.onDownload,
                    onDelete = offlineActions.onDelete,
                )
            } else {
                CloudSection(cloud, showBaseUrl = provider == Provider.OPENAI_COMPATIBLE)
            }
            footer()
        }
    }
}

@Composable
private fun CloudSection(fields: CloudFields, showBaseUrl: Boolean) {
    OutlinedTextField(
        value = fields.model,
        onValueChange = fields.onModel,
        label = { Text(stringResource(R.string.model)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (showBaseUrl) {
        OutlinedTextField(
            value = fields.baseUrl,
            onValueChange = fields.onBaseUrl,
            label = { Text(stringResource(R.string.base_url)) },
            supportingText = { Text(stringResource(R.string.base_url_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    OutlinedTextField(
        value = fields.apiKeyInput,
        onValueChange = fields.onApiKey,
        label = { Text(stringResource(R.string.api_key)) },
        placeholder = { if (fields.hasSavedKey) Text(stringResource(R.string.api_key_saved)) },
        supportingText = { Text(stringResource(R.string.api_key_hint)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = fields.targetLanguage,
        onValueChange = fields.onTargetLanguage,
        label = { Text(stringResource(R.string.target_language)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
