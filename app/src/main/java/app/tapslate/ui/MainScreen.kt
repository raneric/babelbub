package app.tapslate.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import app.tapslate.feature.setup.StartBlocker
import app.tapslate.feature.setup.startBlocker
import app.tapslate.overlay.OverlayService
import app.tapslate.provider.offline.LanguagePackRepository
import app.tapslate.provider.offline.MlKitLanguagePackRepository
import app.tapslate.settings.Provider
import app.tapslate.settings.ScreenScript
import app.tapslate.settings.Settings
import app.tapslate.settings.SettingsRepository
import app.tapslate.translate.OfflineModels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    repository: SettingsRepository,
    packs: LanguagePackRepository = MlKitLanguagePackRepository.shared,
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
    var screenScript by remember { mutableStateOf(ScreenScript.LATIN) }

    // Offline mode
    var offlineSource by remember { mutableStateOf(Settings.AUTO_DETECT) }
    var offlineTarget by remember { mutableStateOf("en") }
    var offlineWifiOnly by remember { mutableStateOf(true) }
    var downloadedPacks by remember { mutableStateOf<Set<String>>(emptySet()) }
    var downloadingPacks by remember { mutableStateOf<Set<String>>(emptySet()) }
    var offlineError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val s = repository.settings.first()
        provider = s.provider
        model = s.model
        baseUrl = s.baseUrl
        targetLanguage = s.targetLanguage
        offlineSource = s.offlineSourceLanguage
        offlineTarget = s.offlineTargetLanguage
        offlineWifiOnly = s.offlineWifiOnly
        screenScript = s.screenScript
        hasKey = repository.hasApiKey(s.provider)
        loaded = true
    }
    val packsCheckFailedText = stringResource(R.string.offline_packs_check_failed)

    /** Re-reads the packs on the phone; on failure says why instead of silently disabling Start. */
    suspend fun refreshPacks() {
        try {
            downloadedPacks = packs.downloaded()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Usually means Google Play services is missing.
            downloadedPacks = emptySet()
            offlineError = packsCheckFailedText.format(e.message ?: e.javaClass.simpleName)
        }
    }

    LaunchedEffect(provider, loaded) {
        if (loaded) hasKey = repository.hasApiKey(provider)
        if (loaded && provider.isOnDevice) refreshPacks()
    }

    // Why Start is disabled, so the user knows what to fix. Null when Start is allowed.
    val blocker = startBlocker(
        loaded = loaded,
        overlayGranted = overlayGranted,
        onDevice = provider.isOnDevice,
        offlineSource = offlineSource,
        offlineTarget = offlineTarget,
        downloadedPacks = downloadedPacks,
        hasKey = hasKey,
        apiKeyInput = apiKeyInput,
        model = model,
        targetLanguage = targetLanguage,
    )
    val canStart = blocker == null
    val startHint = blocker?.message()
    val savedText = stringResource(R.string.saved)
    val downloadFailedText = stringResource(R.string.offline_download_failed)

    suspend fun saveAll() {
        repository.save(
            Settings(
                provider = provider,
                model = model,
                baseUrl = baseUrl,
                targetLanguage = targetLanguage,
                offlineSourceLanguage = offlineSource,
                offlineTargetLanguage = offlineTarget,
                offlineWifiOnly = offlineWifiOnly,
                screenScript = screenScript,
            ),
        )
        if (provider.requiresApiKey && apiKeyInput.isNotBlank()) {
            repository.saveApiKey(provider, apiKeyInput)
            apiKeyInput = ""
            hasKey = true
        }
    }

    fun downloadPack(code: String) {
        if (code in downloadingPacks) return
        offlineError = null
        downloadingPacks = downloadingPacks + code
        scope.launch {
            try {
                packs.download(code, offlineWifiOnly)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                offlineError = downloadFailedText.format(OfflineModels.displayName(code), e.message ?: "")
            } finally {
                downloadingPacks = downloadingPacks - code
                refreshPacks()
            }
        }
    }

    fun deletePack(code: String) {
        offlineError = null
        scope.launch {
            try {
                packs.delete(code)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                offlineError = e.message
            }
            refreshPacks()
        }
    }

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
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    if (provider.isOnDevice) {
                        OfflineSection(
                            sourceLanguage = offlineSource,
                            onSourceLanguage = {
                                offlineSource = it
                                // A known source language tells us which OCR model to use.
                                if (it != Settings.AUTO_DETECT) screenScript = ScreenScript.forLanguage(it)
                            },
                            targetLanguage = offlineTarget,
                            onTargetLanguage = { offlineTarget = it },
                            wifiOnly = offlineWifiOnly,
                            onWifiOnly = { offlineWifiOnly = it },
                            downloaded = downloadedPacks,
                            downloading = downloadingPacks,
                            error = offlineError,
                            onDownload = { downloadPack(it) },
                            onDelete = { deletePack(it) },
                        )
                    } else {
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
                    }
                    Text(stringResource(R.string.screen_text_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.screen_text_body), style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScreenScript.entries.forEach { s ->
                            FilterChip(
                                selected = screenScript == s,
                                onClick = { screenScript = s },
                                label = { Text(s.label) },
                            )
                        }
                    }
                    Button(
                        enabled = loaded,
                        onClick = {
                            scope.launch {
                                saveAll()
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
                Button(
                    // Save first so the bubble uses what is on screen, not the last saved settings.
                    onClick = { scope.launch { saveAll(); onStart() } },
                    enabled = canStart,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.start_bubble))
                }
                if (!canStart && startHint != null) {
                    Text(
                        startHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The hint shown under a disabled Start button. Null when no hint is needed. */
@Composable
private fun StartBlocker.message(): String? = when (this) {
    StartBlocker.Loading -> null
    StartBlocker.OverlayPermission -> stringResource(R.string.start_hint_overlay)
    is StartBlocker.LanguagePack ->
        stringResource(R.string.start_hint_download_pack, OfflineModels.displayName(code))
    StartBlocker.ApiKey -> stringResource(R.string.start_hint_api_key)
    StartBlocker.Model -> stringResource(R.string.start_hint_model)
    StartBlocker.TargetLanguage -> stringResource(R.string.start_hint_target_language)
}
