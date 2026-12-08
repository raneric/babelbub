package app.babelbub.feature.setup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.babelbub.R
import java.util.Currency
import java.util.Locale

/**
 * "Prices in your currency": converts prices found on screen (¥, 元) for display next to
 * the original. Changes are saved at once, so this card has no Save button.
 *
 * @param currency the currency prices are converted into, e.g. "MGA"
 */
@Composable
fun PricesCard(
    enabled: Boolean,
    currency: String,
    onEnabledChange: (Boolean) -> Unit,
    onCurrencySelected: (String) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.prices_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.prices_body), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.prices_enable), modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            if (enabled) {
                Text(stringResource(R.string.prices_currency), style = MaterialTheme.typography.titleSmall)
                CurrencyPicker(selected = currency, onSelect = onCurrencySelected)
                Text(stringResource(R.string.prices_privacy), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun CurrencyPicker(selected: String, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val locale = Locale.getDefault()
    val currencies = remember(locale) {
        Currency.getAvailableCurrencies().sortedBy { it.currencyCode }
    }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(currencyLabel(selected, locale)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            currencies.forEach { c ->
                DropdownMenuItem(
                    text = { Text(currencyLabel(c.currencyCode, locale)) },
                    onClick = {
                        open = false
                        onSelect(c.currencyCode)
                    },
                )
            }
        }
    }
}

/** "MGA · Malagasy Ariary". */
private fun currencyLabel(code: String, locale: Locale): String {
    val name = runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull()
    return if (name == null || name == code) code else "$code · $name"
}
