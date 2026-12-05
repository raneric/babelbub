package app.tapslate.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.tapslate.R
import app.tapslate.overlay.OverlayService
import app.tapslate.settings.Provider
import app.tapslate.settings.Settings
import app.tapslate.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    repository: SettingsRepository,
    overlayGranted: Boolean,
    onGrantOverlay: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val running by OverlayService.running.collectAsState()

    var loaded by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf(Provider.GEMINI) }
    var model by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var targetLanguage by remember { mutableStateOf("") }
    var apiKeyInput by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val s = repository.settings.first()
        provider = s.provider
        model = s.model
        baseUrl = s.baseUrl
        targetLanguage = s.targetLanguage
        hasKey = repository.hasApiKey(s.provider)
        loaded = true
    }
    LaunchedEffect(provider, loaded) {
        if (loaded) hasKey = repository.hasApiKey(provider)
    }

    val canStart = overlayGranted && hasKey && model.isNotBlank() && targetLanguage.isNotBlank()
    val savedText = stringResource(R.string.saved)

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

            // 1. Permission
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.step_overlay_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.step_overlay_body), style = MaterialTheme.typography.bodySmall)
                    if (overlayGranted) {
                        Text("✓ " + stringResource(R.string.granted), color = MaterialTheme.colorScheme.primary)
                    } else {
                        Button(onClick = onGrantOverlay) { Text(stringResource(R.string.grant)) }
                    }
                }
            }

            // 2. Provider (BYOK)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.step_provider_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.step_provider_body), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Provider.entries.forEach { p ->
                            FilterChip(
                                selected = provider == p,
                                onClick = {
                                    if (provider != p) {
                                        provider = p
                                        model = p.defaultModel
                                        baseUrl = p.defaultBaseUrl
                                        apiKeyInput = ""
                                    }
                                },
                                label = { Text(p.label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text(stringResource(R.string.model)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (provider == Provider.OPENAI_COMPATIBLE) {
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text(stringResource(R.string.base_url)) },
                            supportingText = { Text(stringResource(R.string.base_url_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text(stringResource(R.string.api_key)) },
                        placeholder = { if (hasKey) Text(stringResource(R.string.api_key_saved)) },
                        supportingText = { Text(stringResource(R.string.api_key_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = targetLanguage,
                        onValueChange = { targetLanguage = it },
                        label = { Text(stringResource(R.string.target_language)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = loaded,
                        onClick = {
                            scope.launch {
                                repository.save(Settings(provider, model, baseUrl, targetLanguage))
                                if (apiKeyInput.isNotBlank()) {
                                    repository.saveApiKey(provider, apiKeyInput)
                                    apiKeyInput = ""
                                    hasKey = true
                                }
                                savedMessage = savedText
                            }
                        },
                    ) { Text(stringResource(R.string.save)) }
                    savedMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            }

            // 3. Start
            if (running) {
                OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.stop_bubble))
                }
            } else {
                Button(onClick = onStart, enabled = canStart, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.start_bubble))
                }
            }

            Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}
