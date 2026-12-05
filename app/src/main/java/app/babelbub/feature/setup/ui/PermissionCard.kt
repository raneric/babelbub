package app.babelbub.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.babelbub.R

/** Step 1: the "Display over other apps" permission. */
@Composable
fun PermissionCard(granted: Boolean, onGrant: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.step_overlay_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.step_overlay_body), style = MaterialTheme.typography.bodySmall)
            if (granted) {
                Text("✓ " + stringResource(R.string.granted), color = MaterialTheme.colorScheme.primary)
            } else {
                Button(onClick = onGrant) { Text(stringResource(R.string.grant)) }
            }
        }
    }
}
