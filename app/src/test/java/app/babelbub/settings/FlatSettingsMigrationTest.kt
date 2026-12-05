package app.babelbub.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlatSettingsMigrationTest {

    private fun str(name: String) = stringPreferencesKey(name)
    private val apiKey = str("api_key_OPENAI_COMPATIBLE")

    private val oldFlatKeys = listOf(
        "model", "base_url", "target_language", "offline_source_language", "offline_target_language",
    )

    @Test
    fun cloudSelectedInstall() = runTest {
        val old = mutablePreferencesOf(
            str("provider") to "OPENAI_COMPATIBLE",
            str("model") to "mistral-small",
            str("base_url") to "https://api.mistral.ai/v1",
            str("target_language") to "French",
            str("offline_source_language") to "ja",
            str("offline_target_language") to "en",
            booleanPreferencesKey("offline_wifi_only") to false,
            str("screen_script") to "JAPANESE",
            apiKey to "encrypted-blob",
        )
        assertTrue(FlatSettingsMigration.shouldMigrate(old))

        val new = FlatSettingsMigration.migrate(old)

        assertEquals("OPENAI_COMPATIBLE", new[str("provider")])
        assertEquals("mistral-small", new[str("provider.OPENAI_COMPATIBLE.model")])
        assertEquals("https://api.mistral.ai/v1", new[str("provider.OPENAI_COMPATIBLE.baseUrl")])
        // Model and URL belonged to the selected provider only.
        assertNull(new[str("provider.GEMINI.model")])
        assertNull(new[str("provider.ANTHROPIC.baseUrl")])
        // The target language is copied to every cloud provider.
        listOf("GEMINI", "OPENAI_COMPATIBLE", "ANTHROPIC").forEach {
            assertEquals("French", new[str("provider.$it.targetLanguage")])
        }
        assertEquals("ja", new[str("provider.OFFLINE.source")])
        assertEquals("en", new[str("provider.OFFLINE.target")])
        assertEquals("false", new[str("provider.OFFLINE.wifiOnly")])
        assertEquals("JAPANESE", new[str("screen_script")])
        assertEquals("encrypted-blob", new[apiKey])

        oldFlatKeys.forEach { assertNull(it, new[str(it)]) }
        assertNull(new[booleanPreferencesKey("offline_wifi_only")])
        assertEquals(2, new[SettingsKeys.VERSION])
        assertFalse(FlatSettingsMigration.shouldMigrate(new))
    }

    @Test
    fun offlineSelectedInstall() = runTest {
        val old = mutablePreferencesOf(
            str("provider") to "OFFLINE",
            // Switching to offline used to blank the shared model and URL.
            str("model") to "",
            str("base_url") to "",
            str("target_language") to "English",
            str("offline_source_language") to "auto",
            str("offline_target_language") to "de",
            booleanPreferencesKey("offline_wifi_only") to true,
        )
        assertTrue(FlatSettingsMigration.shouldMigrate(old))

        val new = FlatSettingsMigration.migrate(old)

        assertEquals("OFFLINE", new[str("provider")])
        assertNull(new[str("provider.OFFLINE.model")])
        assertNull(new[str("provider.OFFLINE.baseUrl")])
        assertEquals("auto", new[str("provider.OFFLINE.source")])
        assertEquals("de", new[str("provider.OFFLINE.target")])
        assertEquals("true", new[str("provider.OFFLINE.wifiOnly")])
        assertEquals("English", new[str("provider.GEMINI.targetLanguage")])
        oldFlatKeys.forEach { assertNull(it, new[str(it)]) }
    }

    @Test
    fun noSavedProviderMeansGemini() = runTest {
        val new = FlatSettingsMigration.migrate(mutablePreferencesOf(str("model") to "gemini-2.5-pro"))
        assertEquals("gemini-2.5-pro", new[str("provider.GEMINI.model")])
    }

    @Test
    fun freshInstallIsNotMigrated() = runTest {
        assertFalse(FlatSettingsMigration.shouldMigrate(mutablePreferencesOf()))
    }
}
