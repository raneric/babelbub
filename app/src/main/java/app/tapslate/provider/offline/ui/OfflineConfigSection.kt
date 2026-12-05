package app.tapslate.provider.offline.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tapslate.R
import app.tapslate.provider.ProviderConfig
import app.tapslate.provider.offline.LanguagePackUi
import app.tapslate.provider.offline.OfflineError
import app.tapslate.provider.offline.OfflineLanguage
import app.tapslate.provider.offline.OfflineModels
import app.tapslate.provider.offline.OfflineProvider
import app.tapslate.settings.Settings

/** Offline-mode settings: languages and the ML Kit language packs on the phone. */
@Composable
fun OfflineConfigSection(
    config: ProviderConfig,
    onChange: (ProviderConfig) -> Unit,
    packs: LanguagePackUi,
) {
    val sourceLanguage = config[OfflineProvider.SOURCE]
    val targetLanguage = config[OfflineProvider.TARGET]
    val wifiOnly = OfflineProvider.wifiOnly(config)
    val onSourceLanguage = { code: String -> onChange(config.with(OfflineProvider.SOURCE, code)) }
    val onTargetLanguage = { code: String -> onChange(config.with(OfflineProvider.TARGET, code)) }
    val onWifiOnly = { on: Boolean -> onChange(config.with(OfflineProvider.WIFI_ONLY, on.toString())) }
    val onDownload = { code: String -> packs.onDownload(code, wifiOnly) }
    val onDelete = packs.onDelete
    val downloaded = packs.state.downloaded
    val downloading = packs.state.downloading
    val error = packs.state.error

    val languages = OfflineModels.languages
    val autoDetect = stringResource(R.string.offline_auto_detect)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.offline_body), style = MaterialTheme.typography.bodySmall)

        LanguagePicker(
            label = stringResource(R.string.offline_source),
            selectedName = if (sourceLanguage == Settings.AUTO_DETECT) autoDetect
            else OfflineModels.displayName(sourceLanguage),
            options = listOf(OfflineLanguage(Settings.AUTO_DETECT, autoDetect)) + languages,
            onSelect = onSourceLanguage,
        )
        LanguagePicker(
            label = stringResource(R.string.target_language),
            selectedName = OfflineModels.displayName(targetLanguage),
            options = languages,
            onSelect = onTargetLanguage,
        )

        HorizontalDivider()
        Text(stringResource(R.string.offline_packs_title), style = MaterialTheme.typography.titleSmall)

        // Packs the current settings need but that aren't on the phone yet.
        val needed = listOfNotNull(
            sourceLanguage.takeUnless { it == Settings.AUTO_DETECT },
            targetLanguage,
        ).distinct().filter { it !in downloaded && it !in downloading }
        needed.forEach { code ->
            Button(onClick = { onDownload(code) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.offline_download, OfflineModels.displayName(code)))
            }
        }

        downloading.forEach { code ->
            Text(
                stringResource(R.string.offline_downloading, OfflineModels.displayName(code)),
                style = MaterialTheme.typography.bodySmall,
            )
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        downloaded.sortedBy { OfflineModels.displayName(it).lowercase() }.forEach { code ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("✓ " + OfflineModels.displayName(code), modifier = Modifier.weight(1f))
                // English is built in to ML Kit and can't be removed.
                if (code != ENGLISH) {
                    TextButton(onClick = { onDelete(code) }) { Text(stringResource(R.string.offline_delete)) }
                }
            }
        }

        LanguagePicker(
            label = stringResource(R.string.offline_add_pack),
            selectedName = null,
            options = languages.filter { it.code !in downloaded && it.code !in downloading },
            onSelect = onDownload,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.offline_wifi_only), modifier = Modifier.weight(1f))
            Switch(checked = wifiOnly, onCheckedChange = onWifiOnly)
        }
        Text(stringResource(R.string.offline_pack_size), style = MaterialTheme.typography.bodySmall)

        error?.message()?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

private const val ENGLISH = "en"

@Composable
private fun OfflineError.message(): String = when (this) {
    is OfflineError.PacksCheckFailed -> stringResource(R.string.offline_packs_check_failed, detail)
    is OfflineError.DownloadFailed ->
        stringResource(R.string.offline_download_failed, OfflineModels.displayName(code), detail)
    is OfflineError.Other -> detail
}

/** A button that opens a scrollable list of languages. Avoids the still-shifting ExposedDropdownMenu API. */
@Composable
private fun LanguagePicker(
    label: String,
    selectedName: String?,
    options: List<OfflineLanguage>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (selectedName == null) label else "$label: $selectedName",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.name) },
                    onClick = {
                        expanded = false
                        onSelect(option.code)
                    },
                )
            }
        }
    }
}
