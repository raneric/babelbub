package app.babelbub.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.babelbub.R
import app.babelbub.provider.ProviderConfig
import app.babelbub.provider.ProviderUiContext
import app.babelbub.provider.TranslationProvider

/**
 * Step 2: one chip per provider, then the selected provider's own settings.
 * Knows no provider in particular. [footer] is drawn at the bottom of the same card
 * (screen text and Save).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderCard(
    providers: List<TranslationProvider>,
    selected: TranslationProvider,
    onSelect: (String) -> Unit,
    config: ProviderConfig,
    onConfigChange: (ProviderConfig) -> Unit,
    uiContext: ProviderUiContext,
    footer: @Composable ColumnScope.() -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.step_provider_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.step_provider_body), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                providers.forEach { p ->
                    FilterChip(
                        selected = selected.id == p.id,
                        onClick = { onSelect(p.id) },
                        label = { Text(p.label) },
                    )
                }
            }
            selected.ConfigSection(config, onConfigChange, uiContext)
            footer()
        }
    }
}
