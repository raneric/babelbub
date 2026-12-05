package app.tapslate.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tapslate.R
import app.tapslate.settings.ScreenScript

/**
 * "Screen text": the writing system of the screens to translate, which picks the OCR model.
 * Shown inside the provider card, under the provider fields, so it isn't wrapped in a card itself.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenScriptSection(selected: ScreenScript, onSelect: (ScreenScript) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.screen_text_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.screen_text_body), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenScript.entries.forEach { s ->
                FilterChip(
                    selected = selected == s,
                    onClick = { onSelect(s) },
                    label = { Text(s.label) },
                )
            }
        }
    }
}
