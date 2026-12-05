package app.tapslate.provider.offline

import app.tapslate.fakes.FakeLanguagePackRepository
import app.tapslate.ocr.ScreenScript
import app.tapslate.provider.Requirement
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineProviderTest {

    private val packs = FakeLanguagePackRepository(setOf("en", "fr"))
    private val provider = OfflineProvider(packs, OfflineEngines())
    private fun config(source: String, target: String) =
        provider.defaultConfig.with(OfflineProvider.SOURCE, source).with(OfflineProvider.TARGET, target)

    @Test
    fun needsNoApiKey() = runTest {
        assertEquals(false, provider.needsApiKey)
        assertNull(provider.missingRequirement(config("fr", "en"), hasApiKey = false))
    }

    @Test
    fun targetPackIsCheckedFirst() = runTest {
        assertEquals(Requirement.LanguagePack("de"), provider.missingRequirement(config("es", "de"), false))
    }

    @Test
    fun sourcePackMissing() = runTest {
        assertEquals(Requirement.LanguagePack("es"), provider.missingRequirement(config("es", "en"), false))
    }

    @Test
    fun autoDetectSkipsSourceCheck() = runTest {
        assertNull(provider.missingRequirement(config(OfflineProvider.AUTO_DETECT, "fr"), false))
    }

    @Test
    fun packListFailureMeansTargetPackMissing() = runTest {
        packs.listError = IllegalStateException("no play services")
        assertEquals(Requirement.LanguagePack("en"), provider.missingRequirement(config("fr", "en"), false))
    }

    @Test
    fun defaultsMatchPreviousSettings() {
        assertEquals(OfflineProvider.AUTO_DETECT, provider.defaultConfig[OfflineProvider.SOURCE])
        assertEquals("en", provider.defaultConfig[OfflineProvider.TARGET])
        assertEquals(true, OfflineProvider.wifiOnly(provider.defaultConfig))
    }

    @Test
    fun knownSourceLanguagePicksScreenScript() {
        val auto = config(OfflineProvider.AUTO_DETECT, "en")
        assertEquals(ScreenScript.JAPANESE, provider.screenScriptAfterChange(auto, config("ja", "en")))
        assertNull(provider.screenScriptAfterChange(config("ja", "en"), auto))
        // Changing only the target leaves the script alone.
        assertNull(provider.screenScriptAfterChange(config("ja", "en"), config("ja", "fr")))
    }
}
