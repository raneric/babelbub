package app.tapslate.feature.setup

import app.tapslate.settings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartReadinessTest {

    /** Everything ready for a cloud provider; each test breaks one thing. */
    private fun cloud(
        loaded: Boolean = true,
        overlayGranted: Boolean = true,
        hasKey: Boolean = true,
        apiKeyInput: String = "",
        model: String = "gemini-2.5-flash",
        targetLanguage: String = "English",
    ) = startBlocker(
        loaded = loaded,
        overlayGranted = overlayGranted,
        onDevice = false,
        offlineSource = Settings.AUTO_DETECT,
        offlineTarget = "en",
        downloadedPacks = emptySet(),
        hasKey = hasKey,
        apiKeyInput = apiKeyInput,
        model = model,
        targetLanguage = targetLanguage,
    )

    /** Everything ready for offline mode; each test breaks one thing. */
    private fun offline(
        loaded: Boolean = true,
        overlayGranted: Boolean = true,
        source: String = "fr",
        target: String = "en",
        downloaded: Set<String> = setOf("en", "fr"),
    ) = startBlocker(
        loaded = loaded,
        overlayGranted = overlayGranted,
        onDevice = true,
        offlineSource = source,
        offlineTarget = target,
        downloadedPacks = downloaded,
        // Cloud-only fields are irrelevant offline, even when empty.
        hasKey = false,
        apiKeyInput = "",
        model = "",
        targetLanguage = "",
    )

    @Test
    fun notLoadedIsLoading() {
        assertEquals(StartBlocker.Loading, cloud(loaded = false, overlayGranted = false, hasKey = false))
        assertEquals(StartBlocker.Loading, offline(loaded = false, downloaded = emptySet()))
    }

    @Test
    fun missingOverlayWinsOverEverythingElse() {
        assertEquals(
            StartBlocker.OverlayPermission,
            cloud(overlayGranted = false, hasKey = false, model = "", targetLanguage = ""),
        )
        assertEquals(StartBlocker.OverlayPermission, offline(overlayGranted = false, downloaded = emptySet()))
    }

    @Test
    fun offlineTargetPackMissing() {
        assertEquals(StartBlocker.LanguagePack("en"), offline(downloaded = emptySet()))
        assertEquals(StartBlocker.LanguagePack("de"), offline(target = "de"))
    }

    @Test
    fun offlineSourcePackMissing() {
        assertEquals(StartBlocker.LanguagePack("fr"), offline(downloaded = setOf("en")))
    }

    @Test
    fun offlineAutoDetectSkipsSourceCheck() {
        assertNull(offline(source = Settings.AUTO_DETECT, downloaded = setOf("en")))
    }

    @Test
    fun offlineAllPacksPresent() {
        assertNull(offline())
    }

    @Test
    fun cloudSavedOrTypedKeySatisfiesApiKey() {
        assertEquals(StartBlocker.ApiKey, cloud(hasKey = false))
        assertEquals(StartBlocker.ApiKey, cloud(hasKey = false, apiKeyInput = "   "))
        assertNull(cloud(hasKey = true))
        assertNull(cloud(hasKey = false, apiKeyInput = "sk-123"))
    }

    @Test
    fun cloudBlankModel() {
        assertEquals(StartBlocker.Model, cloud(model = " "))
    }

    @Test
    fun cloudBlankTargetLanguage() {
        assertEquals(StartBlocker.TargetLanguage, cloud(targetLanguage = ""))
    }

    @Test
    fun cloudRequirementsInDisplayOrder() {
        assertEquals(StartBlocker.ApiKey, cloud(hasKey = false, model = "", targetLanguage = ""))
        assertEquals(StartBlocker.Model, cloud(model = "", targetLanguage = ""))
    }

    @Test
    fun cloudAllSet() {
        assertNull(cloud())
    }
}
