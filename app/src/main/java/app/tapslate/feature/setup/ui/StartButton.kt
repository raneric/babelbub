package app.tapslate.feature.setup.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.tapslate.R
import app.tapslate.feature.setup.StartBlocker
import app.tapslate.provider.Requirement
import app.tapslate.provider.offline.OfflineModels

/** Step 3: Stop while the bubble is on; otherwise Start, with a hint when it's disabled. */
@Composable
fun StartButton(
    running: Boolean,
    blocker: StartBlocker?,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    if (running) {
        OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.stop_bubble))
        }
        return
    }
    // No wrapper layout: the button and hint sit directly in the screen's column, as before.
    Button(
        onClick = onStart,
        enabled = blocker == null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.start_bubble))
    }
    blocker?.message()?.let { hint ->
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** The hint shown under a disabled Start button. Null when no hint is needed. */
@Composable
private fun StartBlocker.message(): String? = when (this) {
    StartBlocker.Loading -> null
    StartBlocker.OverlayPermission -> stringResource(R.string.start_hint_overlay)
    is StartBlocker.Provider -> requirement.message()
}

@Composable
private fun Requirement.message(): String = when (this) {
    is Requirement.LanguagePack ->
        stringResource(R.string.start_hint_download_pack, OfflineModels.displayName(code))
    Requirement.BaseUrl -> stringResource(R.string.start_hint_base_url)
    Requirement.ApiKey -> stringResource(R.string.start_hint_api_key)
    Requirement.Model -> stringResource(R.string.start_hint_model)
    Requirement.TargetLanguage -> stringResource(R.string.start_hint_target_language)
}
