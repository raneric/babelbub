package app.tapslate.provider.cloud.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import app.tapslate.R
import app.tapslate.provider.ApiKeyField
import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.cloud.LlmProvider

/**
 * Settings fields shared by every AI provider: model, optional base URL, API key and the
 * language to translate into. Emitted straight into the caller's column.
 */
@Composable
fun LlmConfigFields(
    config: ProviderConfig,
    onChange: (ProviderConfig) -> Unit,
    apiKey: ApiKeyField,
    showBaseUrl: Boolean,
    apiKeyOptional: Boolean = false,
) {
    OutlinedTextField(
        value = config[LlmProvider.MODEL],
        onValueChange = { onChange(config.with(LlmProvider.MODEL, it)) },
        label = { Text(stringResource(R.string.model)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (showBaseUrl) {
        OutlinedTextField(
            value = config[LlmProvider.BASE_URL],
            onValueChange = { onChange(config.with(LlmProvider.BASE_URL, it)) },
            label = { Text(stringResource(R.string.base_url)) },
            supportingText = { Text(stringResource(R.string.base_url_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    ApiKeyTextField(apiKey, optional = apiKeyOptional)
    OutlinedTextField(
        value = config[LlmProvider.TARGET_LANGUAGE],
        onValueChange = { onChange(config.with(LlmProvider.TARGET_LANGUAGE, it)) },
        label = { Text(stringResource(R.string.target_language)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * The API key field, rendered the same way by every provider that needs one.
 * @param optional the current settings work without a key (a local server)
 */
@Composable
fun ApiKeyTextField(field: ApiKeyField, optional: Boolean = false) {
    OutlinedTextField(
        value = field.value,
        onValueChange = field.onChange,
        label = { Text(stringResource(if (optional) R.string.api_key_optional else R.string.api_key)) },
        placeholder = { if (field.hasSaved) Text(stringResource(R.string.api_key_saved)) },
        supportingText = { Text(stringResource(R.string.api_key_hint)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}
