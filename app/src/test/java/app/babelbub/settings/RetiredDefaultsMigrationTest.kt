package app.babelbub.settings

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetiredDefaultsMigrationTest {

    private fun str(name: String) = stringPreferencesKey(name)
    private val version = intPreferencesKey("settings_version")

    @Test
    fun removesOldDefaultModels() = runTest {
        val old = mutablePreferencesOf(
            version to 2,
            str("provider.GEMINI.model") to "gemini-2.5-flash",
            str("provider.GEMINI.baseUrl") to "https://generativelanguage.googleapis.com/v1beta",
            str("provider.OPENAI_COMPATIBLE.model") to "gpt-4o-mini",
            str("provider.OPENAI_COMPATIBLE.baseUrl") to "https://api.openai.com/v1",
        )
        assertTrue(RetiredDefaultsMigration.shouldMigrate(old))

        val new = RetiredDefaultsMigration.migrate(old)

        assertNull(new[str("provider.GEMINI.model")])
        assertNull(new[str("provider.OPENAI_COMPATIBLE.model")])
        assertEquals("https://api.openai.com/v1", new[str("provider.OPENAI_COMPATIBLE.baseUrl")])
        assertEquals(3, new[version])
    }

    @Test
    fun keepsModelsTheUserChose() = runTest {
        val old = mutablePreferencesOf(
            version to 2,
            str("provider.GEMINI.model") to "gemini-2.5-pro",
            // Same name on another server: the user's own choice.
            str("provider.OPENAI_COMPATIBLE.model") to "gpt-4o-mini",
            str("provider.OPENAI_COMPATIBLE.baseUrl") to "https://my-proxy.example.com/v1",
        )
        assertFalse(RetiredDefaultsMigration.shouldMigrate(old))
    }

    @Test
    fun runsOnlyOnce() = runTest {
        val current = mutablePreferencesOf(version to 3, str("provider.GEMINI.model") to "gemini-2.5-flash")
        assertFalse(RetiredDefaultsMigration.shouldMigrate(current))
    }

    @Test
    fun followsTheFlatMigration() = runTest {
        val flat = mutablePreferencesOf(str("provider") to "GEMINI", str("model") to "gemini-2.5-flash")
        val perProvider = FlatSettingsMigration.migrate(flat)
        assertFalse(FlatSettingsMigration.shouldMigrate(perProvider))
        assertTrue(RetiredDefaultsMigration.shouldMigrate(perProvider))
        assertNull(RetiredDefaultsMigration.migrate(perProvider)[str("provider.GEMINI.model")])
    }
}
