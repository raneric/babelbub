package app.babelbub.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences

/**
 * Before settings version 3, Save stored every value, defaults included, so users who never
 * touched the model kept the old default forever. This removes stored values that equal a
 * default the app used before version 3; those users then get today's default.
 *
 * Runs once (version 2 → 3). Later saves no longer store defaults, so changing a default
 * in a provider needs no new entry here.
 */
internal object RetiredDefaultsMigration : DataMigration<Preferences> {
    private const val OPENAI_URL = "https://api.openai.com/v1"

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        (currentData[SettingsKeys.VERSION] ?: 0) < SettingsKeys.CURRENT_VERSION &&
            retiredKeys(currentData).isNotEmpty()

    override suspend fun migrate(currentData: Preferences): Preferences {
        val prefs = currentData.toMutablePreferences()
        retiredKeys(currentData).forEach { prefs.remove(it) }
        prefs[SettingsKeys.VERSION] = SettingsKeys.CURRENT_VERSION
        return prefs.toPreferences()
    }

    override suspend fun cleanUp() = Unit

    private fun retiredKeys(prefs: Preferences): List<Preferences.Key<String>> = buildList {
        val geminiModel = SettingsKeys.providerValue("GEMINI", "model")
        if (prefs[geminiModel] == "gemini-2.5-flash") add(geminiModel)

        // Only on OpenAI itself: on another server the same name was the user's own choice.
        val openAiModel = SettingsKeys.providerValue("OPENAI_COMPATIBLE", "model")
        val openAiUrl = prefs[SettingsKeys.providerValue("OPENAI_COMPATIBLE", "baseUrl")] ?: OPENAI_URL
        if (prefs[openAiModel] == "gpt-4o-mini" && openAiUrl == OPENAI_URL) add(openAiModel)
    }
}
