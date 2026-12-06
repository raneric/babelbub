package app.babelbub.translate

import app.babelbub.fakes.FakeProvider
import app.babelbub.fakes.FakeSettingsStore
import app.babelbub.fakes.FakeTextRecognizer
import app.babelbub.ocr.ScreenScript
import app.babelbub.provider.ProviderRegistry
import app.babelbub.settings.AppSettings
import app.babelbub.translate.TranslateScreenUseCase.Result
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class TranslateScreenUseCaseTest {

    private val cloud = FakeProvider(id = "CLOUD", needsApiKey = true)
    private val onDevice = FakeProvider(id = "ON_DEVICE", needsApiKey = false)
    private val local = FakeProvider(id = "LOCAL", needsApiKey = true, keyRequired = { it["host"] != "lan" })
    private val recognizer = FakeTextRecognizer()
    private val recycled = mutableListOf<String>()

    private val cache = TranslationCache()

    private fun useCase(store: FakeSettingsStore) = TranslateScreenUseCase(
        settings = store,
        registry = ProviderRegistry(listOf(cloud, onDevice, local)),
        recognizer = recognizer,
        recycle = { recycled += it },
        cache = cache,
    )

    private fun store(providerId: String, script: ScreenScript = ScreenScript.LATIN) =
        FakeSettingsStore(AppSettings(providerId, script))

    @Test
    fun nullFrame() = runTest {
        assertEquals(Result.NoFrame, useCase(store("CLOUD"))(null))
        assertTrue(recognizer.scripts.isEmpty())
    }

    @Test
    fun noText() = runTest {
        assertEquals(Result.NoText, useCase(store("CLOUD"))("  \n"))
        assertEquals(listOf("  \n"), recycled)
    }

    @Test
    fun missingKeyForKeyRequiringProvider() = runTest {
        assertEquals(Result.MissingApiKey, useCase(store("CLOUD"))("Hello"))
        assertTrue(cloud.createdWith.isEmpty())
    }

    @Test
    fun onDeviceProviderNeedsNoKey() = runTest {
        val result = useCase(store("ON_DEVICE"))("Hello")
        assertTrue(result is Result.Translated)
        assertEquals(null, onDevice.createdWith.single().second)
    }

    @Test
    fun keyOptionalForLocalServer() = runTest {
        val store = store("LOCAL").apply { configs["LOCAL"] = mapOf("model" to "m", "host" to "lan") }
        assertTrue(useCase(store)("Hello") is Result.Translated)
        assertEquals(null, local.createdWith.single().second)
    }

    @Test
    fun savedKeyStillSentToLocalServer() = runTest {
        val store = store("LOCAL").apply {
            keys["LOCAL"] = "lm-studio-key"
            configs["LOCAL"] = mapOf("model" to "m", "host" to "lan")
        }
        useCase(store)("Hello")
        assertEquals("lm-studio-key", local.createdWith.single().second)
    }

    @Test
    fun keyStillRequiredForInternetServer() = runTest {
        val store = store("LOCAL").apply { configs["LOCAL"] = mapOf("model" to "m", "host" to "internet") }
        assertEquals(Result.MissingApiKey, useCase(store)("Hello"))
    }

    @Test
    fun successReturnsTranslatorOutput() = runTest {
        val store = store("CLOUD", ScreenScript.KOREAN).apply {
            keys["CLOUD"] = "sk"
            configs["CLOUD"] = mapOf("model" to "fake-9")
        }

        val result = useCase(store)("Hello\nWorld")

        assertEquals(listOf(ScreenScript.KOREAN), recognizer.scripts)
        result as Result.Translated
        assertEquals(listOf("Hello", "World"), result.segments.map { it.text })
        assertEquals(mapOf(0 to "[0] Hello", 1 to "[1] World"), result.translations)
        val (config, key) = cloud.createdWith.single()
        assertEquals("fake-9", config["model"])
        assertEquals("sk", key)
        assertEquals(listOf("Hello\nWorld"), recycled)
    }

    @Test
    fun linesOfOneParagraphAreTranslatedTogether() = runTest {
        recognizer.lineSpacing = 26 // 6 px between 20 px lines
        val result = useCase(store("ON_DEVICE", ScreenScript.JAPANESE))("今日は\nいい天気")

        result as Result.Translated
        assertEquals(listOf("今日はいい天気"), result.segments.map { it.text })
        assertEquals(mapOf(0 to "[0] 今日はいい天気"), result.translations)
    }

    @Test
    fun imageRecycledWhenRecognitionFails() = runTest {
        recognizer.error = IOException("ocr failed")
        val error = runCatching { useCase(store("ON_DEVICE"))("Hello") }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(listOf("Hello"), recycled)
    }

    @Test
    fun secondTapOfSameScreenIsServedFromCache() = runTest {
        val useCase = useCase(store("ON_DEVICE"))
        val first = useCase("Hello\nWorld") as Result.Translated
        val second = useCase("Hello\nWorld") as Result.Translated

        assertEquals(first.translations, second.translations)
        assertEquals(listOf(listOf("Hello", "World")), onDevice.translated)
    }

    @Test
    fun changingModelBypassesCache() = runTest {
        val store = store("ON_DEVICE")
        useCase(store)("Hello")
        store.configs["ON_DEVICE"] = mapOf("model" to "other")
        useCase(store)("Hello")
        assertEquals(2, onDevice.translated.size)
    }
}
