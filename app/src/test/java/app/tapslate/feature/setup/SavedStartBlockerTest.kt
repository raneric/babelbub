package app.tapslate.feature.setup

import app.tapslate.fakes.FakeProvider
import app.tapslate.fakes.FakeSettingsStore
import app.tapslate.provider.ProviderRegistry
import app.tapslate.provider.Requirement
import app.tapslate.settings.AppSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedStartBlockerTest {

    private val keyed = FakeProvider(id = "KEYED", needsApiKey = true)
    private val keyless = FakeProvider(id = "KEYLESS", needsApiKey = false)
    private val registry = ProviderRegistry(listOf(keyed, keyless))

    @Test
    fun missingOverlayIsReportedFirst() = runTest {
        val settings = FakeSettingsStore(AppSettings(providerId = "KEYED"))
        assertEquals(StartBlocker.OverlayPermission, savedStartBlocker(settings, registry, overlayGranted = false))
    }

    @Test
    fun savedProviderRequirementIsReported() = runTest {
        val settings = FakeSettingsStore(AppSettings(providerId = "KEYED"))
        assertEquals(
            StartBlocker.Provider(Requirement.ApiKey),
            savedStartBlocker(settings, registry, overlayGranted = true),
        )
    }

    @Test
    fun usesTheSavedConfig() = runTest {
        val settings = FakeSettingsStore(
            AppSettings(providerId = "KEYLESS"),
            configs = mutableMapOf("KEYLESS" to mapOf("model" to "")),
        )
        assertEquals(
            StartBlocker.Provider(Requirement.Model),
            savedStartBlocker(settings, registry, overlayGranted = true),
        )
    }

    @Test
    fun readyWithSavedKey() = runTest {
        val settings = FakeSettingsStore(AppSettings(providerId = "KEYED"))
        settings.saveApiKey("KEYED", "secret")
        assertNull(savedStartBlocker(settings, registry, overlayGranted = true))
    }

    @Test
    fun unsavedProviderFallsBackToFirst() = runTest {
        val settings = FakeSettingsStore(AppSettings(providerId = ""))
        assertEquals(
            StartBlocker.Provider(Requirement.ApiKey),
            savedStartBlocker(settings, registry, overlayGranted = true),
        )
    }
}
