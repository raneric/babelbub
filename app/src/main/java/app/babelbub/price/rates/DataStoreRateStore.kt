package app.babelbub.price.rates

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/** Keeps the last downloaded rates as JSON in the app's settings file. */
class DataStoreRateStore(private val store: DataStore<Preferences>) : RateStore {

    override suspend fun load(): RateTable? {
        val text = store.data.first()[KEY] ?: return null
        return runCatching { json.decodeFromString<RateTable>(text) }.getOrNull()
    }

    override suspend fun save(table: RateTable) {
        store.edit { it[KEY] = json.encodeToString(RateTable.serializer(), table) }
    }

    private companion object {
        val KEY = stringPreferencesKey("exchange_rates")
        val json = Json { ignoreUnknownKeys = true }
    }
}
